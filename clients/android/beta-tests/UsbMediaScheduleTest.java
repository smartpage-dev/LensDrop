package app.lensdrop.transfer.usb;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Real registry/outbox, simulated worker completion and resource guards. No Android/network claims. */
public final class UsbMediaScheduleTest {
    static int checks;
    static void ok(boolean v,String m){checks++;if(!v)throw new AssertionError(m);}
    static UsbMediaSchedule.Work next(BetaCaptureStore s,BetaUploadStore out,List<BetaCaptureStore.Capture> rows,boolean up,boolean prep)throws IOException{return UsbMediaSchedule.next(s,out,rows,up,prep,System.currentTimeMillis(),()->{});}
    static void expect(UsbMediaSchedule.Work w,BetaCaptureStore.Capture c,UsbMediaSchedule.Action action,int rank,String message){ok(w!=null&&w.capture.id.equals(c.id)&&w.action==action&&w.priority==rank,message);}
    static void send(BetaUploadStore out,BetaCaptureStore.Capture c)throws IOException{BetaUploadStore.Asset a=out.asset(c,()->{});ok(out.begin(c,a),"dispatch durable");out.receipt(c,a,UUID.randomUUID().toString());}
    public static void main(String[] args)throws Exception{
        Path dir=Files.createTempDirectory("usb-schedule-");try{
            BetaCaptureStore s=new BetaCaptureStore(dir.resolve("private").toFile(),"event",BetaCaptureStoreTest::sync);BetaUploadStore out=new BetaUploadStore(s);
            File f=BetaCaptureStoreTest.jpeg(s.masters,123);JpegStructure.Report info=JpegStructure.scan(f);String run=UUID.randomUUID().toString();
            BetaOutputPolicy opt=new BetaOutputPolicy(BetaOutputPolicy.Mode.BOTH,new OutputProfile("delivery",800,85,0),null),original=new BetaOutputPolicy(BetaOutputPolicy.Mode.ORIGINAL,null,null);
            BetaCaptureStore.Capture local=s.commit(run,"USB","local.jpg",f,info,new BetaOutputPolicy(BetaOutputPolicy.Mode.BOTH,new OutputProfile("delivery",1000,85,0),null));
            BetaCaptureStore.Capture auto=s.commit(run,"USB","auto.jpg",f,info,original,true),manual=s.commit(run,"USB","manual.jpg",f,info,opt),ready=s.commit(run,"USB","ready.jpg",f,info,original);
            List<BetaCaptureStore.Capture> rows=Arrays.asList(local,auto,manual,ready);
            expect(next(s,out,rows,true,true),auto,UsbMediaSchedule.Action.UPLOAD,2,"auto intent before unadmitted work");
            ok(out.admit(manual)&&out.admit(ready),"manual admitted");
            expect(next(s,out,rows,true,true),ready,UsbMediaSchedule.Action.UPLOAD,0,"manual ready takes priority");send(out,ready);
            expect(next(s,out,rows,true,true),manual,UsbMediaSchedule.Action.PREPARE,1,"selected preparation before auto or local");
            expect(next(s,out,rows,true,false),auto,UsbMediaSchedule.Action.UPLOAD,2,"pause preparation still allows ready upload");
            expect(next(s,out,rows,false,true),local,UsbMediaSchedule.Action.PREPARE,4,"paused uploader only local output");
            ok(next(s,out,rows,false,false)==null,"both paused");
            try{UsbMediaSchedule.next(s,out,rows,true,true,System.currentTimeMillis(),()->{throw new IOException("camera pending");});throw new AssertionError("expected guard");}catch(IOException e){ok(e.getMessage().equals("camera pending"),"camera preempts selection");}
            s.process(manual,BetaCaptureStoreTest::encode,()->{});
            expect(next(s,out,rows,true,true),manual,UsbMediaSchedule.Action.UPLOAD,0,"selected derivative dispatched next");send(out,manual);
            expect(next(s,out,rows,true,true),auto,UsbMediaSchedule.Action.UPLOAD,2,"auto follows manual");send(out,auto);
            expect(next(s,out,rows,true,true),local,UsbMediaSchedule.Action.PREPARE,4,"unadmitted local prepared last");s.process(local,BetaCaptureStoreTest::encode,()->{});
            ok(next(s,out,rows,true,true)==null,"no job; no hot spin");ok(out.read(local).state==BetaUploadStore.State.LOCAL_ONLY,"never admit local photo");
            BetaCaptureStore.Capture back=s.commit(run,"USB","backoff.jpg",f,info,original);out.admit(back);BetaUploadStore.Asset asset=out.asset(back,()->{});out.begin(back,asset);out.fail(back,true,System.currentTimeMillis()+60000,"http_429");
            ok(next(s,out,Collections.singletonList(back),true,true)==null,"retry backoff not bypassed");ok(out.retry(back),"explicit retry");expect(next(s,out,Collections.singletonList(back),true,true),back,UsbMediaSchedule.Action.UPLOAD,0,"retry same identity");ok(out.read(back).hash.equals(asset.hash),"identity retained");
            ok(UsbMediaSchedule.followUp(true,27)==120,"fast completion wake");ok(UsbMediaSchedule.followUp(true,301)==400,"large registry yield");ok(UsbMediaSchedule.followUp(false,27)==-1,"idle or deferred fallback only");
            ok(UsbMediaSchedule.estimateSeconds(19,1700)==33,"conditional camera estimate");ok(UsbMediaSchedule.estimateSeconds(0,1700)==-1&&UsbMediaSchedule.estimateSeconds(5,0)==-1,"no unsupported ETA");
            ok(CopyVerifier.rawHash(f,f.length()).equals(info.accepted()?f.getName().substring(0,64):""),"master unchanged");
        }finally{try(var paths=Files.walk(dir)){paths.sorted(Comparator.reverseOrder()).forEach(p->{try{Files.deleteIfExists(p);}catch(IOException e){throw new UncheckedIOException(e);}});}}
        System.out.println("PASS completion-driven media planner: "+checks+" assertions");
    }
}
