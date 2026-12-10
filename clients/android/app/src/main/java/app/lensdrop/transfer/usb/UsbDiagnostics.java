package app.lensdrop.transfer.usb;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.util.*;

/** Read-only event snapshot and best-effort diagnostics, never a gate for acquisition or delivery. */
public final class UsbDiagnostics {
    private static UsbDiagnostics active;
    private final SharedPreferences prefs;private final String key;private final UsbDiagnosticTrace trace;
    private UsbDiagnostics(Context context,String scope){prefs=context.getApplicationContext().getSharedPreferences("usb-diagnostic-trace-v1",Context.MODE_PRIVATE);key=BetaCaptureStore.key(scope);trace=UsbDiagnosticTrace.decode(prefs.getString(key,""));}
    static synchronized UsbDiagnostics open(Context context,String scope){if(active==null||!active.key.equals(BetaCaptureStore.key(scope)))active=new UsbDiagnostics(context,scope);return active;}
    void record(UsbDiagnosticTrace.Kind kind,long a,long b){try{trace.add(System.currentTimeMillis(),kind,a,b);}catch(RuntimeException ignored){}}
    synchronized void flush(){try{String value=trace.takeDirty();if(value!=null)prefs.edit().putString(key,value).apply();}catch(RuntimeException ignored){}}
    private static void inc(Map<String,Long> counts,String key){counts.put(key,counts.getOrDefault(key,0L)+1);}
    /** No new directory or record is created. All values exported are numbers, booleans or fixed enums. */
    public static JSONObject snapshot(Context context,String scope)throws Exception {
        JSONObject report=new JSONObject().put("schema","lensdrop.usb.diagnostics/1").put("scope","selected-event-only").put("snapshot_consistency","best_effort_not_atomic").put("camera_card_complete",false).put("source_originals_may_be_deleted",false);
        if(scope==null||scope.isEmpty())return report.put("registry_status","no_selected_event");
        UsbDiagnostics log=open(context,scope);JSONArray recent=new JSONArray();for(UsbDiagnosticTrace.Entry e:log.trace.entries())recent.put(new JSONObject().put("at_ms",e.time).put("kind",e.kind.name()).put("a",e.a).put("b",e.b));
        JSONArray errorsGuide=new JSONArray();for(UsbDiagnosticTrace.Error e:UsbDiagnosticTrace.Error.values())errorsGuide.put(e.name());JSONArray modesGuide=new JSONArray();for(BetaOutputPolicy.Mode m:BetaOutputPolicy.Mode.values())modesGuide.put(m.name());
        report.put("upload_error_code_legend",errorsGuide).put("output_policy_code_legend",modesGuide).put("recent_activity",recent).put("trace_limit",UsbDiagnosticTrace.LIMIT).put("trace_entries_evicted",log.trace.dropped()).put("trace_field_guide","CAMERA_SAVED: a=event-to-saved ms, b=pending; CAMERA_PENDING: a=pending, b=peak; CAPTURE_COMMITTED: a=bytes,b=policy code; ADMISSION: a=selected,b=admitted; OUTPUT_START: a=source bytes,b=delivery edge; OUTPUT_READY/DEFERRED/FAILED: a=attempt ms; UPLOAD_START: a=bytes; UPLOAD_RECEIPT: a=attempt ms,b=bytes; UPLOAD_RETRY/BLOCKED: a=error code,b=delay ms; UPLOAD_DEFERRED: a=attempt ms; GATE_*: a=pending,b=upload enabled; RESOURCE_SAMPLE: a=thermal status,b=battery tenths C; RESOURCE_PAUSE: a=thermal status; CAMERA_START: a=fast readiness,b=auto upload; CAMERA_FINISH: a=pending,b=0 request/1 ended; switches: a=0 off/1 on; QUEUE_EDIT: a=0 cancel/1 retry,b=changed; BACKGROUND: a=acquiring,b=pending; DESK_OPEN: a=Android API").put("trace_limits","Available since this update; recent events only; abrupt process death can lose unflushed events; no crash stack or SD-card audit");
        SharedPreferences settings=context.getSharedPreferences("transfer",Context.MODE_PRIVATE);String pref="usb-beta2-"+BetaCaptureStore.key(scope);
        report.put("upload_enabled",settings.getBoolean(pref+"-upload",false)).put("auto_new",settings.getBoolean(pref+"-auto",false)).put("draft_selected",settings.getStringSet(pref+"-draft",Collections.emptySet()).size());
        File global=new File(context.getFilesDir(),"lensdrop-usb-beta-v1");File root=new File(global,BetaCaptureStore.key(scope));report.put("free_storage_bytes",context.getFilesDir().getUsableSpace());
        if(!root.exists())return report.put("registry_status","no_usb_registry");
        try{BetaCaptureStore store=new BetaCaptureStore(global,scope,f->{},false);BetaUploadStore uploads=new BetaUploadStore(store);Map<String,Long> sources=new TreeMap<>(),outputs=new TreeMap<>(),states=new TreeMap<>(),errors=new TreeMap<>();long bytes=0,uploadedBytes=0,waiting=0,unreadable=0,earliest=Long.MAX_VALUE,latest=0;List<BetaCaptureStore.Capture> rows=store.list();
            for(BetaCaptureStore.Capture c:rows){inc(sources,c.source);bytes+=c.bytes;earliest=Math.min(earliest,c.time);latest=Math.max(latest,c.time);try{String state=store.state(c);inc(outputs,state.startsWith("OUTPUT_FAILED")?"OUTPUT_FAILED":state.startsWith("READY")?"READY":state.equals("OUTPUT_PENDING")||state.equals("OUTPUT_MISSING")||state.equals("SOURCE_MISSING")||state.equals("ORIGINAL_READY")?state:"OTHER");BetaUploadStore.Job j=uploads.read(c);inc(states,j.state.name());if(j.state==BetaUploadStore.State.UPLOADED)uploadedBytes+=j.bytes;if(j.state==BetaUploadStore.State.QUEUED||j.state==BetaUploadStore.State.DISPATCHED||j.state==BetaUploadStore.State.RETRY){if(!uploads.outputReady(c))waiting++;}if(j.state==BetaUploadStore.State.BLOCKED||j.state==BetaUploadStore.State.RETRY)inc(errors,UsbDiagnosticTrace.error(j.error).name());}catch(Exception e){unreadable++;}}
            report.put("registry_status",unreadable==0?"readable":"partial").put("captures",rows.size()).put("capture_sources",new JSONObject(sources)).put("capture_bytes_logical",bytes).put("first_capture_at_ms",rows.isEmpty()?0:earliest).put("last_capture_at_ms",latest).put("output_states",new JSONObject(outputs)).put("upload_states",new JSONObject(states)).put("upload_error_categories",new JSONObject(errors)).put("receipt_bytes_logical",uploadedBytes).put("waiting_for_delivery_output",waiting).put("unreadable_records",unreadable).put("unregistered_masters",store.orphans().size());
            try{AutoJournal.Summary s=AutoJournal.inspect(store.journals);report.put("acquisition_journal",new JSONObject().put("runs",s.runs).put("interrupted_or_uncertain",s.interrupted).put("pending_handles",s.pending).put("saved",s.saved).put("duplicate_bytes",s.duplicates).put("rejected",s.rejected).put("skipped",s.skipped).put("pre_arm_excluded",s.unarmed).put("gaps",s.gaps).put("manual_saved",s.manualSaved).put("manual_duplicates",s.manualDuplicates).put("manual_rejected",s.manualRejected));}catch(Exception e){report.put("acquisition_journal_unavailable",true);}
        }catch(Exception e){report.put("registry_status","unavailable_or_partial");}
        return report;
    }
}
