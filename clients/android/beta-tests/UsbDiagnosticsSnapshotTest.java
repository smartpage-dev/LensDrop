package app.lensdrop.transfer.usb;
import android.content.Context;import java.io.*;import java.nio.file.*;import java.util.*;import org.json.*;
public final class UsbDiagnosticsSnapshotTest {
    static int n;static void ok(boolean b,String m){if(!b)throw new AssertionError(m);n++;}
    public static void main(String[] args)throws Exception {
        File dir=Files.createTempDirectory("usb-diagnostic-snapshot-").toFile();try{
            Context c=new Context(dir);String a="https://private.example|event-secret|device-secret",b="other-event";
            ok(UsbDiagnostics.snapshot(c,"").getString("registry_status").equals("no_selected_event"),"no scope");
            ok(UsbDiagnostics.snapshot(c,a).getString("registry_status").equals("no_usb_registry"),"no old registry");
            ok(UsbDiagnostics.snapshot(c,a).getString("usb_thermal_profile").equals("EXTRA_OFF"),"default thermal mode in report");
            c.getSharedPreferences("transfer",Context.MODE_PRIVATE).edit().putString(UsbThermalPolicy.KEY,"ADAPTIVE").apply();
            ok(UsbDiagnostics.snapshot(c,a).getString("usb_thermal_profile").equals("ADAPTIVE"),"saved mode in report");
            File base=new File(dir,"lensdrop-usb-beta-v1");ok(!base.exists(),"report never creates registry");
            BetaCaptureStore s=new BetaCaptureStore(base,a,BetaCaptureStoreTest::sync);File f=BetaCaptureStoreTest.jpeg(s.masters,123);JpegStructure.Report r=JpegStructure.scan(f);String run=UUID.randomUUID().toString();
            BetaOutputPolicy orig=new BetaOutputPolicy(BetaOutputPolicy.Mode.ORIGINAL,null,null),opt=new BetaOutputPolicy(BetaOutputPolicy.Mode.OPTIMIZED,new OutputProfile("delivery",800,85,0),null);
            BetaCaptureStore.Capture c1=s.commit(run,"USB","private-filename.jpg",f,r,orig),c2=s.commit(run,"USB","private-filename2.jpg",f,r,opt,true),c3=s.commit(run,"RECOVERED_SD","private-recovery.jpg",f,r,orig);
            BetaUploadStore out=new BetaUploadStore(s);out.admit(c1);BetaUploadStore.Asset asset=out.asset(c1,()->{});out.begin(c1,asset);String photo=UUID.randomUUID().toString();out.receipt(c1,asset,photo);out.admit(c3);out.fail(c3,false,0,"private_secret_error");
            try(AutoJournal j=AutoJournal.begin(s.journals,"private-raw-detail")){j.record("ARMED","-","private-raw-arm");j.record("PENDING",1,"secret-handle");j.record("SAVED",1,"private-filename.jpg");j.record("END","-","private-raw-end");}
            UsbDiagnostics d=UsbDiagnostics.open(c,a);d.record(UsbDiagnosticTrace.Kind.OUTPUT_START,100,800);d.record(UsbDiagnosticTrace.Kind.CAMERA_TRANSFER,200,4000000);d.record(UsbDiagnosticTrace.Kind.CAMERA_PROCESSING,500,1000);d.record(UsbDiagnosticTrace.Kind.MEMORY_SAMPLE,100000,25000);d.record(UsbDiagnosticTrace.Kind.CAMERA_ATTEMPT_REASON,1,1);d.record(UsbDiagnosticTrace.Kind.CAMERA_COPY_FAILURE,5,1);d.flush();
            JSONObject report=UsbDiagnostics.snapshot(c,a);ok(report.getString("registry_status").equals("readable"),"readable");ok(report.getLong("captures")==3,"old captures counted");ok(report.getJSONObject("upload_states").getLong("UPLOADED")==1,"receipt counted");ok(report.getJSONObject("upload_states").getLong("QUEUED")==1,"auto queued");ok(report.getLong("waiting_for_delivery_output")==1,"wait reason");ok(report.getJSONObject("upload_error_categories").getLong("SERVER_OTHER")==1,"unknown error grouped");ok(report.getJSONObject("acquisition_journal").getLong("saved")==1,"journal count");
            JSONObject metrics=report.getJSONObject("recent_metrics");ok(metrics.getLong("transfer_and_sync_bytes_per_second")==20000000,"stage throughput");ok(metrics.getLong("queue_wait_ms_max")==500,"queue wait separate");ok(metrics.getLong("peak_sampled_pss_kib")==100000,"PSS sample");ok(metrics.getJSONObject("attempt_reason_counts").getLong("ASSOCIATION_OBJECT")==1,"fixed skip category");ok(metrics.getJSONObject("copy_failure_stage_counts").getLong("DECODE")==1,"fixed failure stage");String text=report.toString();for(String secret:new String[]{a,"private.example","event-secret","device-secret","private-filename","private-recovery",photo,c1.hash,c1.id,run,"private-raw","private_secret_error"})ok(!text.contains(secret),"privacy: "+secret);
            ok(UsbDiagnostics.snapshot(c,b).getString("registry_status").equals("no_usb_registry"),"scope isolated");ok(UsbDiagnostics.snapshot(c,b).getJSONArray("recent_activity").length()==0,"other scope no trace");ok(UsbDiagnostics.snapshot(c,a).getJSONArray("recent_activity").length()==6,"normal restart trace loaded");
            ok(s.list().size()==3&&out.read(c1).state==BetaUploadStore.State.UPLOADED&&out.read(c2).state==BetaUploadStore.State.QUEUED,"read-only ledgers");ok(f.isFile(),"original kept");
        }finally{try(var paths=Files.walk(dir.toPath())){paths.sorted(Comparator.reverseOrder()).forEach(p->{try{Files.deleteIfExists(p);}catch(IOException e){throw new UncheckedIOException(e);}});}}
        System.out.println("PASS combined USB snapshot: "+n+" assertions (host Context/JSON doubles, real registry/outbox)");
    }
}
