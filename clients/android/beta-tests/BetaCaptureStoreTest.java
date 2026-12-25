package app.lensdrop.transfer.usb;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.nio.channels.FileChannel;

/** Host exercise of the real local registry and output store. ImageIO is a test double, not the Android encoder. */
public final class BetaCaptureStoreTest {
    static int checks;
    static void ok(boolean b,String m){if(!b)throw new AssertionError(m);checks++;}
    interface Action{void run()throws Exception;}
    static void refuses(Action f,String m)throws Exception{try{f.run();throw new AssertionError(m);}catch(IOException|IllegalArgumentException expected){checks++;}}
    static void sync(File d)throws IOException{try(FileChannel c=FileChannel.open(d.toPath(),StandardOpenOption.READ)){c.force(true);}}
    static File jpeg(File dir,int color)throws Exception{File part=File.createTempFile("fixture-",".part",dir);BufferedImage b=new BufferedImage(1200,800,BufferedImage.TYPE_INT_RGB);for(int y=0;y<800;y++)for(int x=0;x<1200;x++)b.setRGB(x,y,color^(x*17+y*13));ImageIO.write(b,"jpeg",part);return CopyVerifier.commit(part,dir,part.length());}
    static OutputStore.Encoder encode(File source){return (dst,p,w,h,guard)->{guard.check();BufferedImage b=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);ImageIO.write(b,"jpeg",dst);try(RandomAccessFile f=new RandomAccessFile(dst,"rw")){f.getFD().sync();}return p.quality;};}
    public static void main(String[] args)throws Exception {
        File dir=Files.createTempDirectory("lensdrop-beta-store-").toFile();try{
            File global=new File(dir,"private");BetaCaptureStore a=new BetaCaptureStore(global,"origin-a|event-a",BetaCaptureStoreTest::sync);BetaCaptureStore b=new BetaCaptureStore(global,"origin-a|event-b",BetaCaptureStoreTest::sync);
            String run=UUID.randomUUID().toString();BetaOutputPolicy original=new BetaOutputPolicy(BetaOutputPolicy.Mode.ORIGINAL,null,null);BetaOutputPolicy both=new BetaOutputPolicy(BetaOutputPolicy.Mode.BOTH,new OutputProfile("delivery",800,85,0),new OutputProfile("print",1000,90,0));BetaOutputPolicy opt=new BetaOutputPolicy(BetaOutputPolicy.Mode.OPTIMIZED,new OutputProfile("delivery",900,85,0),null);
            File f=jpeg(a.masters,0x112233);JpegStructure.Report r=JpegStructure.scan(f);String sha=f.getName().substring(0,64);
            ok(a.orphans().size()==1,"unregistered master remains visible");ok(b.list().isEmpty(),"other event isolated");
            BetaCaptureStore.Capture c1=a.commit(run,"USB","P0001.JPG",f,r,both),c2=a.commit(run,"USB","P0002.JPG",f,r,original),c3=a.commit(UUID.randomUUID().toString(),"USB","P0003.JPG",f,r,opt);
            ok(!c1.id.equals(c2.id)&&!c2.id.equals(c3.id)&&c1.hash.equals(c2.hash),"equal bytes distinct captures");ok(a.list().size()==3&&a.orphans().isEmpty(),"registered only once by file but separately by capture");ok(a.state(c1).equals("OUTPUT_PENDING")&&a.state(c2).equals("ORIGINAL_READY"),"policy snapshot");ok(a.known(sha)&&!b.known(sha),"recovery known-hash event scoped");refuses(()->b.original(c1),"wrong event rejected");refuses(()->b.commit(run,"USB","bad",f,r,both),"wrong master root rejected");
            BetaCaptureStore restarted=new BetaCaptureStore(global,a.scope,BetaCaptureStoreTest::sync);ok(restarted.list().size()==3,"restart durable");ok(restarted.list().stream().anyMatch(c->c.id.equals(c1.id)&&c.policy.key().equals(both.key())),"immutable policy survived");
            refuses(()->restarted.process(c1,x->(dst,p,w,h,g)->{throw new IOException("fake encoder fault");},()->{}),"failure does not become original");restarted.failure(c1,"test fault");ok(restarted.state(c1).startsWith("OUTPUT_FAILED")&&f.isFile(),"failed state/master retained");restarted.retry(c1);ok(restarted.state(c1).equals("OUTPUT_PENDING"),"retry durable");restarted.process(c1,BetaCaptureStoreTest::encode,()->{});ok(restarted.state(c1).equals("READY_BOTH"),"both variants ready");OutputStore.Result delivery=restarted.variant(c1,both.delivery,()->{}),print=restarted.variant(c1,both.print,()->{});ok(delivery.width==800&&print.width==1000,"independent output dimensions");ok(!delivery.file.equals(print.file)&&f.isFile(),"separate variant roots and retained master");
            restarted.process(c3,BetaCaptureStoreTest::encode,()->{});ok(restarted.state(c3).equals("READY_RETAINED_MASTER")&&f.isFile(),"optimized policy never removes master");ok(CopyVerifier.rawHash(f,f.length()).equals(sha),"master byte exact");
            restarted.retry(c1);restarted.process(c1,BetaCaptureStoreTest::encode,()->{});ok(restarted.variant(c1,both.delivery,()->{}).hash.equals(delivery.hash),"verified derivative reused");
            Files.delete(delivery.file.toPath());refuses(()->restarted.variant(c1,both.delivery,()->{}),"missing derivative never falls back");ok(f.isFile(),"failure retains master");
            File f2=jpeg(a.masters,0x998877);ok(restarted.orphans().contains(f2),"orphan after simulated interrupted registration");BetaCaptureStore.Capture recovered=restarted.commit(UUID.randomUUID().toString(),"RECOVERED_LOCAL",f2.getName(),f2,JpegStructure.scan(f2),original);ok(recovered.source.equals("RECOVERED_LOCAL")&&restarted.orphans().isEmpty(),"explicit local recovery");
            File f3=jpeg(a.masters,0x336699);BetaCaptureStore fault=new BetaCaptureStore(global,a.scope,d->{if(d.getName().equals("masters"))throw new IOException("injected directory sync failure");sync(d);});refuses(()->fault.commit(run,"USB","fault",f3,JpegStructure.scan(f3),original),"sync failure does not register success");ok(f3.isFile()&&restarted.orphans().contains(f3),"sync failure retains orphan");
            refuses(()->restarted.capacity(CopyVerifier.LIMIT+1),"source size cap");refuses(()->restarted.budget(2),"invalid storage budget");ok(b.list().isEmpty(),"no cross-event mutation");
            String g=UUID.randomUUID().toString();BetaCaptureStore.Capture autoGroup=restarted.commit(run,"USB","group.JPG",f,r,original,false,g);BetaCaptureStore.Capture autoSingle=restarted.commit(run,"USB","single.JPG",f,r,opt,false,"single");
            BetaCaptureStore again=new BetaCaptureStore(global,a.scope,BetaCaptureStoreTest::sync);ok(again.list().stream().anyMatch(c->c.id.equals(autoGroup.id)&&g.equals(c.autoDelivery)),"group target pinned across restart");ok(again.list().stream().anyMatch(c->c.id.equals(autoSingle.id)&&"single".equals(c.autoDelivery)),"single target durable");ok(!new BetaUploadStore(again).admit(autoGroup),"no parallel manual upload");refuses(()->again.commit(run,"RECOVERED_LOCAL","old.jpg",f,r,original,false,g),"recovered photo cannot be auto assigned");refuses(()->again.commit(run,"USB","dual.jpg",f,r,original,true,g),"dual routing prohibited");
            System.out.println("PASS BetaCaptureStore: "+checks+" assertions (host ImageIO only)");
        }finally{try(java.util.stream.Stream<Path> paths=Files.walk(dir.toPath())){paths.sorted(Comparator.reverseOrder()).forEach(p->{try{Files.deleteIfExists(p);}catch(IOException e){throw new UncheckedIOException(e);}});}}
    }
}
