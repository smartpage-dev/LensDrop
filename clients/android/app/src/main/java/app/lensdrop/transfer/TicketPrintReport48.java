package app.lensdrop.transfer;
import android.content.Context;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;
import org.json.JSONArray;
/** Most recent local attempt in current scope, privacy-safe; never claims paper completion. */
final class TicketPrintReport48 {
    private static String key(String scope)throws Exception{return "ticket-raster-report-v3-"+CloudApi.sha(scope.getBytes(StandardCharsets.UTF_8));}
    private static String historyKey(String scope)throws Exception{return key(scope)+"-history20";}
    static synchronized void record(Context c,String scope,TicketPacket48.Snapshot s,String outcome,long started,TicketTransport op){
        try{JSONObject j=new JSONObject().put("at_ms",System.currentTimeMillis()).put("elapsed_ms",Math.max(0,System.currentTimeMillis()-started)).put("diagnostic",s.diagnostic).put("packet_bytes",s.bytes().length).put("outcome",outcome).put("raster",TicketRasterReport48.summary(s.raster)).put("physical_verified",false);
            TicketLayout48 l=s.layout; j.put("profile",op.profile()).put("connect_ms",op.connectMs).put("write_calls",op.stats.calls).put("write_block_ms",op.stats.writeMs).put("scheduled_inter_write_ms",op.stats.sleepMs).put("scheduled_settle_ms",op.stats.settleMs).put("scheduled_drain_ms",op.stats.drainMs).put("bytes_handed_to_link",op.stats.bytes).put("render",new JSONObject().put("size",l.size.name()).put("aspect",l.aspect.name()).put("gentle",l.gentle).put("row_balanced",l.rowBalanced).put("auto_levels",l.autoLevels).put("brightness",l.brightness).put("contrast",l.contrast).put("fixed_test_tones",s.diagnostic).put("photo_gap",l.photoGap).put("footer_gap",l.footerGap).put("cinema",l.cinema));
            if(s.raster!=null)j.put("raster_sha256",CloudApi.sha(s.raster.bytes()));
            Config cfg=new Config(c);JSONArray before;try{before=history(c,scope);}catch(Exception invalid){before=new JSONArray();}JSONArray after=new JSONArray();JSONObject entry=new JSONObject(j.toString());if(!s.diagnostic)entry.remove("raster_sha256");after.put(entry);for(int i=0;i<Math.min(19,before.length());i++){JSONObject older=before.optJSONObject(i);if(older!=null)after.put(older);}cfg.prefs.edit().putString(key(scope),j.toString()).putString(historyKey(scope),after.toString()).apply();}catch(Exception ignored){}
    }
    static JSONObject read(Context c,String scope)throws Exception{String raw=new Config(c).get(key(scope));if(raw.isEmpty())raw=new Config(c).get("ticket-raster-report-v2-"+CloudApi.sha(scope.getBytes(StandardCharsets.UTF_8)));return raw.isEmpty()?new JSONObject().put("status","none"):new JSONObject(raw);}
    static synchronized JSONArray history(Context c,String scope)throws Exception{String raw=new Config(c).get(historyKey(scope));if(!raw.isEmpty()&&raw.length()<100000)try{JSONArray source=new JSONArray(raw),bounded=new JSONArray();for(int i=0;i<Math.min(20,source.length());i++){JSONObject row=source.optJSONObject(i);if(row!=null)bounded.put(row);}return bounded;}catch(Exception ignored){}JSONArray rows=new JSONArray();JSONObject previous=read(c,scope);if(previous.has("at_ms")){if(!previous.optBoolean("diagnostic"))previous.remove("raster_sha256");rows.put(previous);}return rows;}
    private TicketPrintReport48(){}
}
