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
    /** Fixed event names and numeric fields only; never pass guest URLs or raw exceptions. */
    public enum Flow { TICKET_PREVIEW, TICKET_REQUEST, TICKET_LEDGER_SAVED, TICKET_CONNECT, TICKET_CONNECTED, TICKET_WRITE, TICKET_SENT, TICKET_FAILED_BEFORE_SEND, TICKET_UNKNOWN, TICKET_REJECTED, TICKET_CANCELLED, AUTO_MEDIA_START, AUTO_MEDIA_END, AUTO_MEDIA_DEFERRED, AUTO_MEDIA_ERROR, AUTO_UPLOAD_START, AUTO_UPLOAD_RECEIPT, AUTO_UPLOAD_DEFERRED, AUTO_UPLOAD_RETRY, AUTO_UPLOAD_BLOCKED, AUTO_REGISTER, AUTO_CHUNK, AUTO_STAGE }
    public static synchronized void flow(Context context,String scope,Flow event,long a,long b){
        if(scope==null||scope.isEmpty()||event==null)return;
        try{
            String key=BetaCaptureStore.key(scope);
            // Do not replace an active session's trace for a late result from another scope.
            UsbDiagnostics d=active!=null&&active.key.equals(key)?active:new UsbDiagnostics(context,scope);
            d.record(UsbDiagnosticTrace.Kind.valueOf(event.name()),a,b);
            if(d!=active||event==Flow.TICKET_SENT||event==Flow.TICKET_UNKNOWN||event==Flow.TICKET_FAILED_BEFORE_SEND||event==Flow.TICKET_REJECTED||event==Flow.AUTO_MEDIA_END||event==Flow.AUTO_MEDIA_DEFERRED||event==Flow.AUTO_MEDIA_ERROR||event==Flow.AUTO_UPLOAD_RECEIPT||event==Flow.AUTO_UPLOAD_RETRY||event==Flow.AUTO_UPLOAD_BLOCKED)d.flush();
        }catch(RuntimeException ignored){}
    }
    static synchronized void background(Context context,String scope,UsbDiagnosticTrace.Kind kind,long a,long b){try{String key=BetaCaptureStore.key(scope);UsbDiagnostics d=active!=null&&active.key.equals(key)?active:new UsbDiagnostics(context,scope);d.record(kind,a,b);d.flush();}catch(RuntimeException ignored){}}
    private static void inc(Map<String,Long> counts,String key){counts.put(key,counts.getOrDefault(key,0L)+1);}
    private static JSONObject recentMetrics(List<UsbDiagnosticTrace.Entry> entries)throws Exception{
        long cloudBytes=0,cloudMs=0,cloudSamples=0,registerMs=0,registerSamples=0,chunkBytes=0,chunkMs=0,chunkSamples=0;
        long transfers=0,bytes=0,transferMs=0,validation=0,validationMs=0,processing=0,queueMs=0,processingMs=0,maxWait=0,peakPending=0,peakPss=0,peakHeap=0,memorySamples=0;
        Map<String,Long> reasonCounts=new TreeMap<>(),failureStages=new TreeMap<>();
        for(UsbDiagnosticTrace.Entry e:entries)switch(e.kind){
            case CAMERA_TRANSFER:if(e.a>=0&&e.b>0){transfers++;transferMs+=e.a;bytes+=e.b;}break;
            case CAMERA_VALIDATION:if(e.a>=0){validation++;validationMs+=e.a;}break;
            case CAMERA_PROCESSING:if(e.a>=0&&e.b>=0){processing++;queueMs+=e.a;processingMs+=e.b;maxWait=Math.max(maxWait,e.a);}break;
            case CAMERA_PENDING:peakPending=Math.max(peakPending,e.b);break;
            case MEMORY_SAMPLE:memorySamples++;peakPss=Math.max(peakPss,e.a);peakHeap=Math.max(peakHeap,e.b);break;
            case CAMERA_ATTEMPT_REASON:if(e.a>=0&&e.a<UsbDiagnosticTrace.CameraReason.values().length)inc(reasonCounts,UsbDiagnosticTrace.CameraReason.values()[(int)e.a].name());break;
            case CAMERA_COPY_FAILURE:if(e.a>=0&&e.a<UsbDiagnosticTrace.CopyStage.values().length)inc(failureStages,UsbDiagnosticTrace.CopyStage.values()[(int)e.a].name());break;
            case AUTO_UPLOAD_RECEIPT:if(e.a>0&&e.b>=0){cloudBytes+=e.a;cloudMs+=e.b;cloudSamples++;}break;
            case AUTO_REGISTER:if(e.a>=0){registerMs+=e.a;registerSamples++;}break;
            case AUTO_CHUNK:if(e.a>0&&e.b>=0){chunkBytes+=e.a;chunkMs+=e.b;chunkSamples++;}break;
            default:break;
        }
        return new JSONObject().put("auto_receipt_samples",cloudSamples).put("auto_receipt_bytes",cloudBytes).put("auto_receipt_attempt_ms",cloudMs).put("auto_registration_samples",registerSamples).put("auto_registration_ms",registerMs).put("auto_chunk_samples",chunkSamples).put("auto_chunk_bytes",chunkBytes).put("auto_chunk_ms",chunkMs).put("auto_chunk_bytes_per_second",chunkMs>0?chunkBytes*1000/chunkMs:0).put("scope","retained_activity_samples_only").put("transfer_samples",transfers).put("transfer_bytes",bytes).put("transfer_and_sync_ms_total",transferMs).put("transfer_and_sync_bytes_per_second",transferMs>0?bytes*1000/transferMs:0).put("validation_samples",validation).put("validation_ms_total",validationMs).put("processing_samples",processing).put("queue_wait_ms_total",queueMs).put("queue_wait_ms_max",maxWait).put("processing_ms_total",processingMs).put("peak_camera_pending_observed",peakPending).put("memory_samples",memorySamples).put("peak_sampled_pss_kib",peakPss).put("peak_sampled_java_heap_kib",peakHeap).put("attempt_reason_counts",new JSONObject(reasonCounts)).put("copy_failure_stage_counts",new JSONObject(failureStages));
    }
    /** No new directory or record is created. All values exported are numbers, booleans or fixed enums. */
    public static JSONObject snapshot(Context context,String scope)throws Exception {
        JSONObject report=new JSONObject().put("schema","lensdrop.usb.diagnostics/2").put("scope","selected-event-only").put("snapshot_consistency","best_effort_not_atomic").put("camera_card_complete",false).put("source_originals_may_be_deleted",false);
        if(scope==null||scope.isEmpty())return report.put("registry_status","no_selected_event");
        UsbDiagnostics log=open(context,scope);List<UsbDiagnosticTrace.Entry> entries=log.trace.entries();JSONArray recent=new JSONArray();for(UsbDiagnosticTrace.Entry e:entries)recent.put(new JSONObject().put("at_ms",e.time).put("kind",e.kind.name()).put("a",e.a).put("b",e.b));
        JSONArray errorsGuide=new JSONArray();for(UsbDiagnosticTrace.Error e:UsbDiagnosticTrace.Error.values())errorsGuide.put(e.name());JSONArray modesGuide=new JSONArray();for(BetaOutputPolicy.Mode m:BetaOutputPolicy.Mode.values())modesGuide.put(m.name());
        JSONArray reasonGuide=new JSONArray(),stageGuide=new JSONArray();for(UsbDiagnosticTrace.CameraReason e:UsbDiagnosticTrace.CameraReason.values())reasonGuide.put(e.name());for(UsbDiagnosticTrace.CopyStage e:UsbDiagnosticTrace.CopyStage.values())stageGuide.put(e.name());
        report.put("recent_metrics",recentMetrics(entries)).put("camera_attempt_reason_legend",reasonGuide).put("camera_copy_failure_stage_legend",stageGuide).put("upload_error_code_legend",errorsGuide).put("output_policy_code_legend",modesGuide).put("recent_activity",recent).put("trace_limit",UsbDiagnosticTrace.LIMIT).put("trace_entries_evicted",log.trace.dropped()).put("trace_field_guide","CAMERA_SAVED: a=event-to-saved ms, b=pending; CAMERA_PENDING: a=pending, b=peak; CAPTURE_COMMITTED: a=bytes,b=policy code; ADMISSION: a=selected,b=admitted; OUTPUT_START: a=source bytes,b=delivery edge; OUTPUT_READY/DEFERRED/FAILED: a=attempt ms; UPLOAD_START: a=bytes; UPLOAD_RECEIPT: a=attempt ms,b=bytes; UPLOAD_RETRY/BLOCKED: a=error code,b=delay ms; UPLOAD_DEFERRED: a=attempt ms; GATE_*: a=pending,b=upload enabled; RESOURCE_SAMPLE: a=thermal status,b=battery tenths C; RESOURCE_PAUSE: a=thermal status,b=reason (0 in older builds); THERMAL_PROFILE: a=mode; RESOURCE_GATE: a=camera reason,b=media reason; CAMERA_START_BLOCKED/CAMERA_RESOURCE_STOP: a=reason,b=thermal status; CAMERA_START: a=fast readiness,b=auto upload; CAMERA_FINISH: a=pending,b=0 request/1 ended; switches: a=0 off/1 on; QUEUE_EDIT: a=0 cancel/1 retry,b=changed; BACKGROUND: a=acquiring,b=pending; DESK_OPEN: a=Android API; CAMERA_ATTEMPT_REASON/CAMERA_COPY_FAILURE: a=reason or stage code,b=attempt; CAMERA_TRANSFER: a=transfer+file sync ms,b=bytes; CAMERA_VALIDATION: a=post-transfer validation+master commit ms,b=metadata/readiness ms; CAMERA_PROCESSING: a=observed queue wait ms,b=processing ms incl retries/registry commit; MEMORY_SAMPLE: a=process PSS KiB,b=used Java heap KiB; MEDIA_PICK: a=priority (0 manual ready,1 manual prepare,2 auto ready,3 auto prepare,4 other prepare),b=registry rows; TICKET_*: a=route (0 inline USB,1 ticket screen),b=phase detail (0 unless noted); TICKET_REJECTED: b=1 permission/setup,2 context/busy,3 ledger/link; TICKET_FAILED_BEFORE_SEND: b=1 ledger,2 connection,3 context/write; AUTO_MEDIA_*: a=elapsed ms (0 start),b=1 dispatched transfer,0 otherwise; AUTO_UPLOAD_START/RECEIPT/DEFERRED: a=bytes,b=elapsed ms; AUTO_UPLOAD_RETRY/BLOCKED: a=attempt count,b=retry delay ms; AUTO_REGISTER: a=registration/sync pass ms,b=0; AUTO_CHUNK: a=request bytes,b=request duration ms; AUTO_STAGE: a=local verification ms,b=bytes; LOCAL_PREVIEW_READY: a=local capture age at visible decode ms,b=observed camera pending; LOCAL_PREVIEW_FAILED: a=0,b=observed camera pending").put("trace_limits","Available since this update; recent events only; abrupt process death can lose unflushed events; no crash stack or SD-card audit");
        SharedPreferences settings=context.getSharedPreferences("transfer",Context.MODE_PRIVATE);String pref="usb-beta2-"+BetaCaptureStore.key(scope);
        report.put("last_camera_compatibility_report",settings.getString(pref+"-camera-compat-report","")).put("last_camera_compatibility_at_ms",settings.getString(pref+"-camera-compat-at","0"));
        JSONArray thermalModes=new JSONArray(),thermalReasons=new JSONArray();for(UsbThermalPolicy.Mode m:UsbThermalPolicy.Mode.values())thermalModes.put(m.name());for(UsbThermalPolicy.Reason reason:UsbThermalPolicy.Reason.values())thermalReasons.put(reason.name());
        UsbThermalPolicy.Mode mode;try{mode=UsbThermalPolicy.Mode.parse(settings.getString(UsbThermalPolicy.KEY,null));}catch(ClassCastException e){mode=UsbThermalPolicy.Mode.CONSERVATIVE;}
        report.put("usb_thermal_profile",mode.name()).put("usb_thermal_mode_legend",thermalModes).put("usb_thermal_reason_legend",thermalReasons);
        report.put("upload_enabled",settings.getBoolean(pref+"-upload",false)).put("auto_new",settings.getBoolean(pref+"-auto",false)).put("draft_selected",settings.getStringSet(pref+"-draft",Collections.emptySet()).size()).put("automatic_qr_upload_enabled",settings.getBoolean(pref+"-qr-upload",true));
        File global=new File(context.getFilesDir(),"lensdrop-usb-beta-v1");File root=new File(global,BetaCaptureStore.key(scope));report.put("free_storage_bytes",context.getFilesDir().getUsableSpace());
        if(!root.exists())return report.put("registry_status","no_usb_registry");
        try{BetaCaptureStore store=new BetaCaptureStore(global,scope,f->{},false);BetaUploadStore uploads=new BetaUploadStore(store);Map<String,Long> sources=new TreeMap<>(),outputs=new TreeMap<>(),states=new TreeMap<>(),errors=new TreeMap<>();long bytes=0,uploadedBytes=0,waiting=0,unreadable=0,earliest=Long.MAX_VALUE,latest=0;List<BetaCaptureStore.Capture> rows=store.list();
            for(BetaCaptureStore.Capture c:rows){inc(sources,c.source);bytes+=c.bytes;earliest=Math.min(earliest,c.time);latest=Math.max(latest,c.time);try{String state=store.state(c);inc(outputs,state.startsWith("OUTPUT_FAILED")?"OUTPUT_FAILED":state.startsWith("READY")?"READY":state.equals("OUTPUT_PENDING")||state.equals("OUTPUT_MISSING")||state.equals("SOURCE_MISSING")||state.equals("ORIGINAL_READY")?state:"OTHER");if(!c.autoDelivery.isEmpty()){inc(states,"SHARED_AUTOMATIC_QR_QUEUE");continue;}BetaUploadStore.Job j=uploads.read(c);inc(states,j.state.name());if(j.state==BetaUploadStore.State.UPLOADED)uploadedBytes+=j.bytes;if(j.state==BetaUploadStore.State.QUEUED||j.state==BetaUploadStore.State.DISPATCHED||j.state==BetaUploadStore.State.RETRY){if(!uploads.outputReady(c))waiting++;}if(j.state==BetaUploadStore.State.BLOCKED||j.state==BetaUploadStore.State.RETRY)inc(errors,UsbDiagnosticTrace.error(j.error).name());}catch(Exception e){unreadable++;}}
            report.put("registry_status",unreadable==0?"readable":"partial").put("captures",rows.size()).put("capture_sources",new JSONObject(sources)).put("capture_bytes_logical",bytes).put("first_capture_at_ms",rows.isEmpty()?0:earliest).put("last_capture_at_ms",latest).put("output_states",new JSONObject(outputs)).put("upload_states",new JSONObject(states)).put("upload_error_categories",new JSONObject(errors)).put("receipt_bytes_logical",uploadedBytes).put("waiting_for_delivery_output",waiting).put("unreadable_records",unreadable).put("unregistered_masters",store.orphans().size());
            try{AutoJournal.Summary s=AutoJournal.inspect(store.journals);report.put("acquisition_journal",new JSONObject().put("runs",s.runs).put("interrupted_or_uncertain",s.interrupted).put("pending_handles",s.pending).put("saved",s.saved).put("duplicate_bytes",s.duplicates).put("rejected",s.rejected).put("skipped",s.skipped).put("pre_arm_excluded",s.unarmed).put("gaps",s.gaps).put("manual_saved",s.manualSaved).put("manual_duplicates",s.manualDuplicates).put("manual_rejected",s.manualRejected));}catch(Exception e){report.put("acquisition_journal_unavailable",true);}
        }catch(Exception e){report.put("registry_status","unavailable_or_partial");}
        return report;
    }
}
