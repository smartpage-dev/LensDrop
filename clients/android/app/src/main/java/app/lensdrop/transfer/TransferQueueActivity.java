package app.lensdrop.transfer;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.*;
import app.lensdrop.transfer.usb.UsbSavedWork;
import app.lensdrop.transfer.usb.UsbDeskActivity;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Live, event-scoped monitor; USB camera may remain armed when using the inline dialog. */
public final class TransferQueueActivity extends Activity {
    private Monitor monitor;
    @Override public void onCreate(Bundle b){super.onCreate(b);LinearLayout page=LuceUi.screen(this,"Upload Queue / 上載佇列","All admitted sources · verified receipt and guest-link status are separate.",true);monitor=new Monitor(this,page);}
    @Override protected void onResume(){super.onResume();monitor.resume();}
    @Override protected void onPause(){monitor.pause();super.onPause();}
    @Override protected void onDestroy(){monitor.close();super.onDestroy();}
    static void showInline(Activity a){LinearLayout body=LuceUi.column(a);body.setPadding(LuceUi.dp(a,12),0,LuceUi.dp(a,12),0);ScrollView scroll=new ScrollView(a);scroll.addView(body);Monitor m=new Monitor(a,body);AlertDialog d=new AlertDialog.Builder(a).setTitle("Upload Queue").setView(scroll).setPositiveButton("Close",null).create();d.setOnDismissListener(x->m.close());d.show();m.resume();}
    private static final class Monitor {
        final Activity host;final Config config;final String scope,iv;final TextView status,counts;final LinearLayout list;final Spinner filter;final ExecutorService io=Executors.newSingleThreadExecutor();final Handler ui=new Handler(Looper.getMainLooper());final AtomicBoolean reading=new AtomicBoolean();boolean active;volatile boolean closed;String last="";
        final Runnable timer=new Runnable(){public void run(){if(!active||closed)return;refresh();ui.postDelayed(this,2000);}};
        Monitor(Activity host,LinearLayout page){this.host=host;config=new Config(host);scope=config.get("scope");iv=config.get("iv");status=LuceUi.notice(host,page,"Reading saved queue…");counts=LuceUi.label(host,page,"",18,true);
            filter=new Spinner(host);filter.setAdapter(new ArrayAdapter<String>(host,android.R.layout.simple_spinner_dropdown_item,new String[]{"Pending","All","Uploaded"}));page.addView(filter);filter.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> a,View v,int p,long id){last="";refresh();}public void onNothingSelected(AdapterView<?> a){}});
            LuceUi.action(host,page,"Resume admitted USB uploads",true,()->{if(!same())return;new AlertDialog.Builder(host).setTitle("Resume USB transfer?").setMessage("Resume both automatic QR jobs and admitted manual USB uploads. Local-only unselected photos will not upload. Existing guest identity is retained.").setPositiveButton("Resume",(d,n)->{if(!same())return;String key=UsbSavedWork.preferenceKey(scope);if(config.prefs.edit().putBoolean(key+"-upload",true).putBoolean(key+"-qr-upload",true).commit())UsbTransferControl.resume(host);refresh();}).setNegativeButton("Cancel",null).show();});
            LuceUi.action(host,page,"Pause all photo uploads",false,()->{if(!same())return;UsbTransferControl.pause(host);refresh();});
            LuceUi.action(host,page,"Retry blocked uploads / links",false,()->{if(!same())return;new AlertDialog.Builder(host).setMessage("Retry in the same event, with unchanged guest links and original upload identities. No local-only photo is admitted.").setPositiveButton("Retry",(d,n)->retry()).setNegativeButton("Cancel",null).show();});
            LuceUi.label(host,page,"Watch Folder resumes through its existing Event start/resume controls. QR or print state never substitutes for a verified upload. Manual USB offsets are not reported until the receipt.",12,false);
            list=LuceUi.column(host);page.addView(list);
        }
        boolean same(){return !closed&&!scope.isEmpty()&&scope.equals(config.get("scope"))&&iv.equals(config.get("iv"));}
        void resume(){active=true;ui.removeCallbacks(timer);ui.post(timer);}void pause(){active=false;ui.removeCallbacks(timer);}void close(){pause();closed=true;io.shutdownNow();}
        void retry(){if(!same()||io.isShutdown())return;io.execute(()->{if(!same())return;try{if(!TransferLane.enter()){ui.post(()->status.setText("Transfer checkpoint busy; pause uploads then Retry."));return;}try(QueueDb q=new QueueDb(host)){if(!same())return;q.retryBlocked(scope);q.retryAssignments(scope);q.retryEarlySingles(scope);q.getWritableDatabase().execSQL("UPDATE jobs SET early_next=0,delivery_next=0 WHERE scope=? AND uri LIKE 'lensdrop-usb://capture/%' AND state NOT IN ('retired_local','skipped')",new Object[]{scope});UsbSavedWork.retryManual(host,scope);SavedMediaWake49.changed();}finally{TransferLane.leave();}ui.post(()->{last="";refresh();});}catch(Exception e){ui.post(()->status.setText("Retry needs attention; queue retained."));}});}
        void refresh(){if(!active||!same()||io.isShutdown()||!reading.compareAndSet(false,true))return;final String selected=String.valueOf(filter.getSelectedItem());io.execute(()->{try{TransferQueueOverview data=TransferQueueOverview.read(host,scope,selected);String reason=UsbSavedWork.pauseReason(host);String key=UsbSavedWork.preferenceKey(scope);String net=network(host);String rate=TransferSpeed481.label(scope,data.usbKnownRemaining);if(!rate.isEmpty())net+=" · "+rate;String head=(config.prefs.getBoolean("transfer_os_timeout",false)?"Android session timeout — resume explicitly.":UsbTransferControl.requested(config)?EventService.RUNNING.get()?"Saved USB background transfer enabled":"USB recovery requested; open Resume if worker is not running":"USB saved-photo worker paused / not started")+"\nManual "+(config.prefs.getBoolean(key+"-upload",false)?"ON":"OFF")+" · QR "+(config.prefs.getBoolean(key+"-qr-upload",true)?"ON":"OFF")+" · Watch "+(config.active()?"ON":"OFF")+"\n"+net+(reason.isEmpty()?UsbDeskActivity.cameraHasPriority()?" · Camera priority":"":" · "+reason);
                    ui.post(()->{if(!active||!same()||!selected.equals(String.valueOf(filter.getSelectedItem())))return;status.setText(head);counts.setText(data.summary());StringBuilder sig=new StringBuilder(selected);for(TransferQueueOverview.Row x:data.rows)sig.append(x.name).append(x.state).append(x.offset).append(x.next).append(x.error);if(sig.toString().equals(last))return;last=sig.toString();list.removeAllViews();for(TransferQueueOverview.Row x:data.rows){LinearLayout card=LuceUi.card(host,list,x.name,x.source+" · "+x.state);String text=x.bytes+" bytes"+(x.offset>=0?" · confirmed offset "+x.offset:"");if(x.next>System.currentTimeMillis())text+=" · retry after "+new java.text.SimpleDateFormat("HH:mm:ss",java.util.Locale.ROOT).format(new java.util.Date(x.next));if(!x.error.isEmpty()&&!"none".equals(x.error))text+="\n"+x.error;LuceUi.label(host,card,text,12,false);}if(data.rows.isEmpty())LuceUi.label(host,list,"No matching photos.",14,false);else if(data.rows.size()>=120)LuceUi.label(host,list,"Showing latest 120 matching records; counts include all readable rows.",12,false);});
                }catch(Exception e){ui.post(()->{if(active)status.setText("Queue unavailable; originals unchanged.");});}finally{reading.set(false);}});}
    }
    static String network(Context c){try{android.net.ConnectivityManager m=c.getSystemService(android.net.ConnectivityManager.class);android.net.Network n=m.getActiveNetwork();android.net.NetworkCapabilities x=n==null?null:m.getNetworkCapabilities(n);if(x==null)return "No active network";return (x.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN)?"VPN":x.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)?"Wi-Fi":x.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR)?"Cellular":"Other network")+(x.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)?" · validated":" · not validated");}catch(Exception e){return "Network status unknown";}}
}
