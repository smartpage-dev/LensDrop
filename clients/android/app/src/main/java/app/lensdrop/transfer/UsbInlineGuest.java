package app.lensdrop.transfer;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.SystemClock;
import android.webkit.WebView;
import org.json.*;
import java.io.IOException;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Guest actions hosted by the foreground USB activity. No Activity switch for QR or ticket.
 * The USB media worker calls processOne; every network operation uses the shared lane and
 * existing camera-first guard. Capture targets are durable and never inferred from arrival order. */
public final class UsbInlineGuest {
    private final Activity host;
    private final Config config;
    private final String scope,base,secret,iv;
    private final BooleanSupplier foreground;
    private final Consumer<String> status;
    private final UsbGuestJournal journal;
    private final UsbInlineTicket tickets;
    private volatile long retryAt;
    private final java.util.concurrent.ConcurrentMap<String,String> pending=new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.concurrent.ConcurrentMap<String,Long> delayed=new java.util.concurrent.ConcurrentHashMap<>();
    private volatile boolean draftPending;
    public UsbInlineGuest(Activity a,String scope,BooleanSupplier foreground,BooleanSupplier resourceSafe,Consumer<String> status)throws Exception {
        this.host=a;this.scope=scope;this.foreground=foreground;this.status=status;
        config=new Config(a);base=config.get("base");secret=config.get("secret");iv=config.get("iv");
        journal=new UsbGuestJournal(a,scope);pending.putAll(journal.pendingLiveRequests());draftPending=journal.liveDraft()!=null;tickets=new UsbInlineTicket(a,scope,this::current,resourceSafe,status);
    }
    public boolean current(){return foreground.getAsBoolean()&&scope.equals(config.get("scope"))&&base.equals(config.get("base"))&&secret.equals(config.get("secret"))&&iv.equals(config.get("iv"));}
    private void guard(MediaWorkGuard gate)throws IOException{gate.check();if(!current())throw new MediaWorkGuard.Deferred();}
    public String group()throws IOException{return journal.liveGroup();}
    public String draft()throws IOException{return journal.liveDraft();}
    public String groupFor(String capture)throws IOException{return journal.captureGroup(capture);}
    public String singleFor(String capture)throws IOException{return journal.captureSingle(capture);}
    public boolean singlePending(String capture)throws IOException{return journal.singleRequested(capture)&&singleFor(capture)==null;}
    public boolean groupDone(String capture)throws IOException {String target=groupFor(capture);return target!=null&&target.equals(journal.captureGroupDone(capture));}
    public String groupLabel()throws Exception {String id=group();if(id==null)return "No group · tap New group";JSONObject g=journal.read(id);return g==null?"Group needs verification":g.getString("label");}
    public void newGroup()throws Exception{if(!current())throw new IllegalStateException("Event or screen changed");journal.requestLiveGroup();draftPending=true;retryAt=0;}
    public void requestSingle(String capture)throws IOException {if(!current())throw new IOException("Event or screen changed");journal.requestSingle(capture);if(journal.captureSingle(capture)==null)pending.put("live-s-"+capture,"single");delayed.remove("live-s-"+capture);retryAt=0;}
    public void requestGroup(String capture,String target)throws Exception{if(!current())throw new IOException("Event or screen changed");journal.requestGroup(capture,target);if(!target.equals(journal.captureGroupDone(capture)))pending.put("live-g-"+capture,target);delayed.remove("live-g-"+capture);retryAt=0;}
    public void retry(){retryAt=0;delayed.clear();}
    public boolean hasPending(){return draftPending||!pending.isEmpty();}
    public String linkLabel(String id)throws Exception{JSONObject g=journal.read(id);return g==null?"QR not ready":g.getString("label");}
    public WebView qrView(String id)throws Exception {JSONObject g=journal.read(id);if(g==null)return null;return GuestQrDialog.view(host,scope,g.getString("guest_path"));}
    public void show(String id,boolean print){if(id==null){status.accept("QR not ready yet. Upload / link first.");return;}try{if(!current())throw new IllegalStateException("Event or screen changed");JSONObject g=journal.read(id);if(g==null)throw new IllegalStateException("QR not ready");if(print)tickets.confirm(g);else GuestQrDialog.show(host,scope,g.getString("label"),g.getString("guest_path"));}catch(Exception e){status.accept("QR unavailable; check event and saved link.");}}
    public void history(Consumer<String> viewGroup){try{List<JSONObject> groups=journal.cachedGroups();if(groups.isEmpty()){status.accept("No saved group QR yet.");return;}String[] labels=new String[groups.size()];for(int i=0;i<labels.length;i++)labels[i]=groups.get(i).getString("label");new AlertDialog.Builder(host).setTitle("Previous group QR · display only").setItems(labels,(d,n)->{JSONObject g=groups.get(n);String id=g.optString("id");new AlertDialog.Builder(host).setTitle(g.optString("label")).setMessage("Showing a saved link does not change the current receiving group. Check guest access before delivery.").setPositiveButton("View photos",(x,y)->viewGroup.accept(id)).setNeutralButton("Show QR",(x,y)->show(id,false)).setNegativeButton("Close",null).show();}).setNegativeButton("Close",null).show();}catch(Exception e){status.accept("Group history needs inspection.");}}
    public boolean ticketSending(){return tickets.sending();}public void pause(){tickets.pause();}
    public void close(){tickets.close();}
    private JSONObject groupLink(CloudApi api,String id,MediaWorkGuard gate)throws Exception{guard(gate);JSONObject g=api.call("/v1/device/deliveries/"+UsbGuestRules.uuid(id),null);if(!id.equals(g.getString("id"))||!"open".equals(g.getString("state")))throw new IllegalStateException("Group no longer open");journal.save(g,"group");return g;}
    /** At most one verified group creation, single link, or group membership operation per media turn. */
    public boolean processOne(Map<String,String> uploaded,MediaWorkGuard gate)throws IOException {
        if(!current()||SystemClock.elapsedRealtime()<retryAt)return false;
        String draft=draftPending&&SystemClock.elapsedRealtime()>=delayed.getOrDefault("draft",0L)?journal.liveDraft():null,capture=null,target=null,key="draft";boolean single=false;
        if(draft==null){for(Map.Entry<String,String> e:new TreeMap<>(pending).entrySet()){guard(gate);String id=e.getKey().substring(7);if(!uploaded.containsKey(id)||SystemClock.elapsedRealtime()<delayed.getOrDefault(e.getKey(),0L))continue;key=e.getKey();capture=id;single="single".equals(e.getValue());target=single?null:e.getValue();break;}}
        if(draft==null&&capture==null)return false;
        if(!TransferLane.enter()){retryAt=SystemClock.elapsedRealtime()+1000;return false;}
        try{guard(gate);try(CloudApi api=new CloudApi(host,base,config.token(),config.cellular())){
            JSONObject identity=api.call("/v1/device",null);guard(gate);if(!scope.equals(api.origin()+"|"+identity.getJSONObject("event").getString("id")+"|"+identity.getString("device_id")))throw new IllegalStateException("Cloud identity mismatch");
            if(draft!=null){JSONObject created=api.call("/v1/device/deliveries",new JSONObject().put("id",draft).put("kind","group").put("label","Group 0000").put("auto_label",true));if(!draft.equals(created.getString("id")))throw new IllegalStateException("Group receipt mismatch");groupLink(api,draft,gate);guard(gate);journal.activateLiveGroup(draft);draftPending=false;delayed.remove("draft");post("New group ready. Select photos for this guest.");return true;}
            String photo=UsbGuestRules.uuid(uploaded.get(capture));
            if(single){guard(gate);JSONObject r=api.call("/v1/device/photos/"+photo+"/single",new JSONObject());if(!photo.equals(r.getString("photo_id"))||!r.optBoolean("ready"))throw new IllegalStateException("Single receipt mismatch");guard(gate);JSONObject g=api.call("/v1/device/deliveries/"+UsbGuestRules.uuid(r.getString("id")),null);if(!r.getString("id").equals(g.getString("id"))||!r.getString("guest_path").equals(g.getString("guest_path"))||!"open".equals(g.getString("state")))throw new IllegalStateException("Single link unavailable");journal.save(g,"single");journal.confirmCaptureSingle(capture,g.getString("id"));post("Single QR ready.");}
            else {groupLink(api,target,gate);journal.pin(photo,target);guard(gate);JSONObject r=api.call("/v1/device/photos/"+photo+"/delivery",new JSONObject().put("delivery_id",target));if(!photo.equals(r.getString("photo_id"))||!target.equals(r.getString("delivery_id")))throw new IllegalStateException("Group receipt mismatch");boolean found=false;JSONArray rows=r.getJSONArray("collections");for(int i=0;i<rows.length();i++){JSONObject g=rows.getJSONObject(i);if(target.equals(g.getString("id"))&&"group".equals(g.getString("kind"))&&"open".equals(g.getString("state")))found=true;}if(!found)throw new IllegalStateException("Group membership not confirmed");journal.confirm(photo,target);journal.confirmCaptureGroup(capture,target);post("Photo linked to its selected group.");}
            pending.remove(key);delayed.remove(key);return true;
        }}catch(MediaWorkGuard.Deferred e){throw e;}catch(Exception e){delayed.put(key,SystemClock.elapsedRealtime()+15000);post("Guest link waiting / needs attention. Same capture and guest retained; retry after 15s or tap Retry guest.");return false;}finally{TransferLane.leave();}
    }
    private void post(String text){host.runOnUiThread(()->{if(current())status.accept(text);});}
}
