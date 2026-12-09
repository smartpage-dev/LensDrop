package app.lensdrop.cameraprobe;

import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Host-only contract tests; the encoder is injected, no Android/USB execution. */
public final class AutoOutputQueueTest {
    static int checks;
    static final JpegStructure.Check GUARD=()->{};
    static void ok(boolean value,String why){if(!value)throw new AssertionError(why);checks++;}
    interface Action{void run()throws Exception;}
    static void rejects(Action a,String why)throws Exception{try{a.run();throw new AssertionError("accepted "+why);}catch(IOException|IllegalArgumentException expected){checks++;}}
    static File source(File dir,int orientation)throws Exception{byte[] data=MpfIndexTest.make(ByteOrder.LITTLE_ENDIAN,true,orientation).bytes;File p=File.createTempFile("raw-",".part",dir);Files.write(p.toPath(),data);return CopyVerifier.commit(p,dir,data.length);}
    static final OutputProfile D=new OutputProfile("delivery",1600,78,0), P=new OutputProfile("print",1800,90,0);
    public static void main(String[] args)throws Exception{
        Path root=Files.createTempDirectory("automatic-output-");try{
            File originals=root.resolve("probe-jpegs").toFile();ok(originals.mkdir(),"original root");
            AutoOutputQueue q=new AutoOutputQueue(root.toFile());
            AutoOutputQueue.Policy original=new AutoOutputQueue.Policy(AutoOutputQueue.Mode.ORIGINAL,null,null),both=new AutoOutputQueue.Policy(AutoOutputQueue.Mode.BOTH,D,P),opt=new AutoOutputQueue.Policy(AutoOutputQueue.Mode.OPTIMIZED,D,P);
            rejects(()->new AutoOutputQueue.Policy(AutoOutputQueue.Mode.OPTIMIZED,null,P),"missing delivery");
            rejects(()->new AutoOutputQueue.Policy(AutoOutputQueue.Mode.OPTIMIZED,D,new OutputProfile("print",0,100,0)),"original print requirement");
            File a=source(originals,1),b=source(originals,2),c=source(originals,3),d=source(originals,4),e=source(originals,5);byte[] aBytes=Files.readAllBytes(a.toPath());
            ok(q.register(a,JpegStructure.scan(a),original)==null&&q.list().isEmpty(),"original only untouched");
            AutoOutputQueue.Job j=q.register(a,JpegStructure.scan(a),opt), jb=q.register(b,JpegStructure.scan(b),both), jc=q.register(c,JpegStructure.scan(c),opt),jd=q.register(d,JpegStructure.scan(d),opt),je=q.register(e,JpegStructure.scan(e),opt);
            ok(q.list().size()==5,"durable jobs");ok(q.register(a,JpegStructure.scan(a),both).policy.mode==AutoOutputQueue.Mode.OPTIMIZED,"policy snapshot immutable");
            ok(q.needsWork(j),"pending");ok(!q.releaseOriginal(j,j.id,GUARD)&&a.isFile(),"no cleanup before both derivatives");
            int[] encodes={0};AutoOutputQueue.EncoderFactory enc=f->(dest,profile,w,h,guard)->{encodes[0]++;guard.check();try(FileOutputStream o=new FileOutputStream(dest)){o.write(MpfIndexTest.jpeg(w,h));o.getFD().sync();}return profile.quality;};
            rejects(()->q.process(j,f->(dest,p,w,h,g)->{if(p.purpose.equals("print"))throw new IOException("simulated print failure");return enc.encoder(f).encode(dest,p,w,h,g);},GUARD),"print failure");
            ok(q.verified(j,GUARD).size()==1&&a.isFile(),"partial delivery retained, original retained");
            ok(!q.releaseOriginal(j,j.id,GUARD)&&a.isFile(),"partial cannot clean");
            AutoOutputQueue reopened=new AutoOutputQueue(root.toFile());
            List<OutputStore.Result> ready=reopened.process(j,enc,GUARD);ok(ready.size()==2&&encodes[0]==2,"retry reuses delivery");
            ok(Arrays.equals(aBytes,Files.readAllBytes(a.toPath())),"original unchanged");ok(!reopened.needsWork(j),"ready");
            ok(reopened.status(j,ready).equals("READY_SD_CONFIRM"),"explicit verification needed");
            ok(!reopened.releaseOriginal(j,"0".repeat(64),GUARD)&&a.isFile(),"wrong SD hash never removes source");
            rejects(()->reopened.releaseOriginal(j,j.id,()->{throw new IOException("cancelled");}),"cancelled cleanup");ok(a.isFile(),"cancel leaves source");
            ok(reopened.releaseOriginal(j,j.id,GUARD)&&!a.exists(),"matched proof releases only temporary original");
            ok(reopened.verified(j,GUARD).size()==2,"output accessible without source");
            ok(reopened.status(j,reopened.verified(j,GUARD)).equals("OPTIMIZED_ONLY"),"release evidence survives restart");
            ok(!reopened.releaseOriginal(j,j.id,GUARD),"idempotent cleanup");
            AutoOutputQueue blockedSync=new AutoOutputQueue(root.toFile(),f->{throw new IOException("injected directory sync failure");});


            List<OutputStore.Result> rb=reopened.process(jb,enc,GUARD);ok(reopened.status(jb,rb).equals("READY_BOTH"),"both mode");ok(!reopened.releaseOriginal(jb,jb.id,GUARD)&&b.exists(),"BOTH never deletes");
            ok(ready.get(0).hash.equals(rb.get(0).hash)&&!ready.get(0).source.equals(rb.get(0).source)&&!ready.get(0).name().equals(rb.get(0).name()),"identical derivative hashes preserve distinct source IDs");
            List<OutputStore.Result> rc=reopened.process(jc,enc,GUARD);Files.write(rc.get(0).file.toPath(),new byte[]{1,2,3});rejects(()->reopened.releaseOriginal(jc,jc.id,GUARD),"corrupt derivative refuses cleanup");ok(c.exists(),"corruption preserves source");
            List<OutputStore.Result> rd=reopened.process(jd,enc,GUARD);Files.delete(d.toPath());ok(reopened.status(jd,rd).equals("SOURCE_MISSING"),"unexplained source loss distinguished");
            rejects(()->reopened.process(je,enc,()->{throw new IOException("stopped");}),"cancelled generation");ok(e.exists()&&reopened.needsWork(je),"interruption durable");
            reopened.process(je,enc,GUARD);rejects(()->blockedSync.releaseOriginal(je,je.id,GUARD),"sync failure blocks cleanup");ok(e.isFile(),"sync failure preserves original");
            Path eMarker=root.resolve("probe-auto-jobs").resolve(je.id+".release");AutoOutputQueue afterMarker=new AutoOutputQueue(root.toFile(),f->{AutoOutputQueue.hostDirectorySync(f);if(f.toPath().equals(root)&&Files.exists(eMarker))throw new IOException("simulated interruption after durable release marker");});
            rejects(()->afterMarker.releaseOriginal(je,je.id,GUARD),"interrupted after release marker");ok(e.isFile()&&Files.exists(eMarker),"original retained after marker interruption");ok(reopened.releaseOriginal(je,je.id,GUARD)&&!e.exists(),"verified retry after release marker");

            ByteArrayOutputStream z=new ByteArrayOutputStream();OutputStore.export(Arrays.asList(ready.get(0),rb.get(0)),z,GUARD,"source_sha256\tstate\tpolicy\n"+j.id+"\tOPTIMIZED_ONLY\t"+opt.key()+"\n"+jb.id+"\tREADY_BOTH\t"+both.key()+"\n");Set<String> names=new HashSet<>();try(ZipInputStream in=new ZipInputStream(new ByteArrayInputStream(z.toByteArray()))){ZipEntry entry;while((entry=in.getNextEntry())!=null){names.add(entry.getName());in.readAllBytes();}}ok(names.size()==4&&names.contains("retention-ledger.tsv")&&names.contains("outputs/"+ready.get(0).name())&&names.contains("outputs/"+rb.get(0).name()),"export retains provenance without original");
            // Corrupt marker never implies a valid optimized-only state.
            Files.writeString(root.resolve("probe-auto-jobs").resolve(j.id+".release"),"bad");ok(reopened.status(j,reopened.verified(j,GUARD)).equals("RELEASE_EVIDENCE_INVALID"),"release evidence verified");
        }finally{try(java.util.stream.Stream<Path> walk=Files.walk(root)){for(Path p:(Iterable<Path>)walk.sorted(Comparator.reverseOrder())::iterator)Files.deleteIfExists(p);}}
        System.out.println("PASS automatic output queue, policy snapshot, interrupted jobs, distinct identities, independent profiles, proof-gated cleanup and export: "+checks+" assertions (host encoder)");
    }
}
