package app.lensdrop.transfer.usb;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

public final class BetaUploadStoreTest {
    static int n;
    static void ok(boolean v,String m){if(!v)throw new AssertionError(m);n++;}
    static void refuses(BetaCaptureStoreTest.Action r,String m)throws Exception{try{r.run();throw new AssertionError(m);}catch(IOException|IllegalArgumentException expected){n++;}}
    static BetaUploadStore.State state(BetaUploadStore out,BetaCaptureStore.Capture c)throws IOException{return out.read(c).state;}
    public static void main(String[] args)throws Exception{
        File dir=Files.createTempDirectory("beta2-outbox-").toFile();try{
            File global=new File(dir,"usb");BetaCaptureStore st=new BetaCaptureStore(global,"https://cloud|event|device",BetaCaptureStoreTest::sync);BetaUploadStore out=new BetaUploadStore(st);
            String session=UUID.randomUUID().toString();BetaOutputPolicy orig=new BetaOutputPolicy(BetaOutputPolicy.Mode.ORIGINAL,null,null),both=new BetaOutputPolicy(BetaOutputPolicy.Mode.BOTH,new OutputProfile("delivery",800,85,0),new OutputProfile("print",1000,90,0));
            File file=BetaCaptureStoreTest.jpeg(st.masters,0x123456);JpegStructure.Report report=JpegStructure.scan(file);
            BetaCaptureStore.Capture old=st.commit(session,"USB","old.jpg",file,report,orig);
            // Simulate the exact Beta 1 v1 registry row, with no automatic admission field.
            File oldRecord=new File(st.records,old.id+".capture");String line=old.line();st.write(oldRecord,"1"+line.substring(1,line.lastIndexOf('\t'))+"\n",true);old=st.readCapture(oldRecord);
            ok(!old.autoUpload&&state(out,old)==BetaUploadStore.State.LOCAL_ONLY,"legacy v1 is local only");
            List<BetaCaptureStore.Capture> manual=new ArrayList<>(),auto=new ArrayList<>();
            for(int i=0;i<10;i++)manual.add(st.commit(session,"USB","manual.jpg",file,report,orig));
            for(int i=0;i<30;i++)auto.add(st.commit(session,"USB","auto.jpg",file,report,orig,true));
            ok(st.list().size()==41,"distinct capture IDs even for identical bytes");ok(auto.stream().map(c->c.id).distinct().count()==30,"stable unique job ids");
            for(BetaCaptureStore.Capture c:auto)ok(state(out,c)==BetaUploadStore.State.QUEUED,"auto intent atomic with new capture");
            for(int i=0;i<3;i++)ok(out.admit(manual.get(i)),"confirmed manual admission");ok(!out.admit(manual.get(0)),"manual admission idempotent");
            BetaCaptureStore.Capture recovered=st.commit(session,"RECOVERED_SD","recover.jpg",file,report,orig);ok(state(out,recovered)==BetaUploadStore.State.LOCAL_ONLY,"recovered stays local");refuses(()->st.commit(session,"RECOVERED_SD","invalid.jpg",file,report,orig,true),"auto recovery forbidden");
            BetaCaptureStore restarted=new BetaCaptureStore(global,st.scope,BetaCaptureStoreTest::sync);BetaUploadStore next=new BetaUploadStore(restarted);for(int i=0;i<10;i++)ok(state(next,manual.get(i))==(i<3?BetaUploadStore.State.QUEUED:BetaUploadStore.State.LOCAL_ONLY),"3/10 consent survives restart");
            BetaCaptureStore.Capture c=auto.get(0);BetaUploadStore.Asset a=next.asset(c,()->{});ok(a.file.equals(file)&&a.hash.equals(c.hash)&&a.bytes==c.bytes,"original byte identity");ok(next.cancel(c),"pre-dispatch cancel");ok(state(next,c)==BetaUploadStore.State.CANCELLED,"durable tombstone overrides auto");ok(next.admit(c),"explicit readmission");ok(next.begin(c,a),"persist identity before network");ok(!next.cancel(c),"unknown outcome not cancelled");
            next.fail(c,true,0,"offline");ok(state(next,c)==BetaUploadStore.State.RETRY,"retry queued");ok(next.read(c).hash.equals(a.hash),"retry uses same payload");ok(next.begin(c,a),"repeat dispatch same identity");String photo=UUID.randomUUID().toString();next.receipt(c,a,photo);ok(state(next,c)==BetaUploadStore.State.UPLOADED&&next.read(c).photo.equals(photo),"verified receipt survives");ok(!next.admit(c)&&!next.cancel(c)&&!next.retry(c),"receipt terminal");
            BetaCaptureStore.Capture derivative=st.commit(session,"USB","derived.jpg",file,report,both,true);ok(!next.outputReady(derivative),"wait for derived output");refuses(()->next.asset(derivative,()->{}),"no original fallback");restarted.process(derivative,BetaCaptureStoreTest::encode,()->{});ok(next.outputReady(derivative),"derivative ready");BetaUploadStore.Asset d=next.asset(derivative,()->{});ok(!d.file.equals(file)&&d.hash.equals(restarted.variant(derivative,both.delivery,()->{}).hash),"delivery not print or master");ok(next.begin(derivative,d),"derived dispatch");ok(!next.begin(derivative,a)&&state(next,derivative)==BetaUploadStore.State.BLOCKED,"immutable changed payload blocks");ok(next.read(derivative).hash.equals(d.hash),"old payload identity retained");
            BetaCaptureStore foreign=new BetaCaptureStore(global,"https://cloud|other|device",BetaCaptureStoreTest::sync);BetaUploadStore isolated=new BetaUploadStore(foreign);refuses(()->isolated.read(c),"cross-event refused");ok(foreign.list().isEmpty(),"other event untouched");
            BetaCaptureStore.Capture race=auto.get(1);ExecutorService ex=Executors.newFixedThreadPool(2);try{Future<Boolean> dispatch=ex.submit(()->next.begin(race,a));Future<Boolean> cancel=ex.submit(()->next.cancel(race));ok(dispatch.get()!=cancel.get(),"cancel and dispatch mutually exclusive");}finally{ex.shutdownNow();}
            BetaCaptureStore fault=new BetaCaptureStore(global,st.scope,directory->{if(directory.equals(st.records))throw new IOException("injected record sync fault");BetaCaptureStoreTest.sync(directory);});BetaUploadStore bad=new BetaUploadStore(fault);refuses(()->bad.begin(auto.get(2),a),"durability fault prevents dispatch acknowledgment");ok(file.isFile()&&CopyVerifier.rawHash(file,file.length()).equals(a.hash),"master unchanged throughout");
            System.out.println("PASS BetaUploadStore: "+n+" assertions (host, no network or Android)");
        }finally{try(java.util.stream.Stream<Path> paths=Files.walk(dir.toPath())){paths.sorted(Comparator.reverseOrder()).forEach(p->{try{Files.deleteIfExists(p);}catch(IOException e){throw new UncheckedIOException(e);}});}}
    }
}
