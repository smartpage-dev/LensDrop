package app.lensdrop.cameraprobe;

import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Host contract/atomic store tests. Encoder is injected; Android ImageDecoder is NOT exercised. */
public final class OutputProfileTest {
    static int checks;static void ok(boolean yes,String why){if(!yes)throw new AssertionError(why);checks++;}
    interface Action {void run()throws Exception;}
    static void rejects(Action a,String why)throws Exception{try{a.run();throw new AssertionError("accepted "+why);}catch(IOException|IllegalArgumentException expected){checks++;}}
    public static void main(String[] args)throws Exception{
        OutputProfile balanced=new OutputProfile("delivery",2400,85,0),web=new OutputProfile("delivery",1600,78,100),print=new OutputProfile("print",1800,90,0),original=new OutputProfile("delivery",0,100,0);
        ok(Arrays.equals(balanced.dimensions(6000,4000,1),new int[]{2400,1600}),"balanced");ok(Arrays.equals(print.dimensions(6000,4000,6),new int[]{1200,1800}),"portrait print");ok(Arrays.equals(web.dimensions(6000,4000,1),new int[]{1600,1067}),"web rounding");
        for(int o=0;o<=8;o++){int[] d=balanced.dimensions(6000,4000,o);ok(d[0]==(o>=5?1600:2400)&&d[1]==(o>=5?2400:1600),"orientation "+o);}
        ok(Arrays.equals(balanced.dimensions(640,480,1),new int[]{640,480}),"no upscale");ok(Arrays.equals(balanced.dimensions(4000,4000,1),new int[]{2400,2400}),"square");ok(Arrays.equals(original.dimensions(6000,4000,8),new int[]{4000,6000}),"original display dimensions");
        ok(Arrays.equals(web.attempts(),new int[]{78,68,60}),"bounded target attempts");ok(!web.meets(102401)&&web.meets(102400),"byte target threshold");ok(balanced.meets(99999999),"no target");ok(!balanced.key().equals(new OutputProfile("print",2400,85,0).key()),"independent purpose identity");ok(!web.key().equals(new OutputProfile("delivery",1600,78,0).key()),"target identity");
        rejects(()->new OutputProfile("upload",1600,80,0),"purpose");rejects(()->new OutputProfile("delivery",799,80,0),"edge");rejects(()->new OutputProfile("delivery",6001,80,0),"edge cap");rejects(()->new OutputProfile("delivery",1600,59,0),"quality");rejects(()->new OutputProfile("delivery",0,90,0),"original compression");rejects(()->new OutputProfile("delivery",0,100,1),"original target");rejects(()->new OutputProfile("delivery",6000,85,0).dimensions(6000,6000,1),"pixel cap");
        Path root=Files.createTempDirectory("output-contract-");try{
            File sourceDir=root.resolve("originals").toFile();ok(sourceDir.mkdir(),"source folder");byte[] bytes=MpfIndexTest.make(ByteOrder.LITTLE_ENDIAN,true,6).bytes;File part=File.createTempFile("raw-",".part",sourceDir);Files.write(part.toPath(),bytes);File src=CopyVerifier.commit(part,sourceDir,bytes.length);File folder=root.resolve("variants").toFile();OutputStore store=new OutputStore(folder);int[] count={0};OutputStore.Encoder mock=(f,p,w,h,g)->{count[0]++;g.check();try(FileOutputStream out=new FileOutputStream(f)){out.write(MpfIndexTest.jpeg(w,h));out.getFD().sync();}return p.quality;};JpegStructure.Check guard=()->{};
            OutputStore.Result orig=store.create(src,original,mock,guard);ok(orig.file.equals(src)&&orig.hash.equals(OutputStore.sourceId(src))&&orig.mode.equals("original")&&count[0]==0,"original pass-through");
            OutputStore.Result r=store.create(src,balanced,mock,guard);ok(r.width==128&&r.height==192&&r.mode.equals("derived")&&count[0]==1,"derived geometry");ok(!r.file.equals(src)&&r.source.equals(orig.source)&&r.profile.equals(balanced.key()),"source link");ok(Arrays.equals(bytes,Files.readAllBytes(src.toPath())),"source unchanged");
            OutputStore reopened=new OutputStore(folder);OutputStore.Result reused=reopened.create(src,balanced,mock,guard);ok(reused.hash.equals(r.hash)&&count[0]==1,"restart idempotence");
            OutputStore.Result pr=reopened.create(src,print,mock,guard);ok(count[0]==2&&!pr.file.equals(r.file),"separate print output");
            OutputProfile target=new OutputProfile("delivery",1600,85,1);OutputStore.Result tr=reopened.create(src,target,mock,guard);ok(!tr.targetMet&&tr.bytes>1024,"unmet target explicit");
            OutputProfile cancelled=new OutputProfile("delivery",3000,90,0);rejects(()->reopened.create(src,cancelled,(f,p,w,h,g)->{Files.write(f.toPath(),new byte[]{1,2,3});throw new IOException("cancelled");},guard),"cancelled encoder");ok(reopened.existing(src,cancelled,guard)==null,"no partial result");
            OutputProfile wrong=new OutputProfile("delivery",1800,90,0);rejects(()->reopened.create(src,wrong,(f,p,w,h,g)->{Files.write(f.toPath(),MpfIndexTest.jpeg(32,32));return p.quality;},guard),"wrong dimensions");ok(reopened.existing(src,wrong,guard)==null,"no invalid output");
            ByteArrayOutputStream zip=new ByteArrayOutputStream();OutputStore.export(Arrays.asList(orig,r,pr,tr),zip,guard);int entries=0;String manifest=null;try(ZipInputStream in=new ZipInputStream(new ByteArrayInputStream(zip.toByteArray()))){ZipEntry e;while((e=in.getNextEntry())!=null){entries++;byte[] data=in.readAllBytes();if(e.getName().equals("output-manifest.tsv"))manifest=new String(data,java.nio.charset.StandardCharsets.UTF_8);else if(e.getName().equals("outputs/"+orig.name()))ok(Arrays.equals(data,bytes),"ZIP original exact");}}ok(entries==5&&manifest!=null&&manifest.contains(r.row())&&manifest.contains(tr.row()),"ZIP manifest");
            rejects(()->OutputStore.export(Arrays.asList(r,r),new ByteArrayOutputStream(),guard),"duplicate output name");Files.write(r.file.toPath(),new byte[]{1,2,3});rejects(()->reopened.create(src,balanced,mock,guard),"corrupt cached result");rejects(()->OutputStore.export(Collections.singletonList(r),new ByteArrayOutputStream(),guard),"corrupt export");
            // Larger source and actual resize contract; injected encoder still stands in for Android.
            byte[] large=MpfIndexTest.jpeg(1200,900);byte[] oriented=MpfIndexTest.join(Arrays.copyOfRange(large,0,2),MpfIndexTest.exif(6,ByteOrder.LITTLE_ENDIAN),Arrays.copyOfRange(large,2,large.length));File largePart=File.createTempFile("raw-",".part",sourceDir);Files.write(largePart.toPath(),oriented);File largeSrc=CopyVerifier.commit(largePart,sourceDir,oriented.length);OutputProfile smaller=new OutputProfile("delivery",800,85,0);OutputStore.Result lr=reopened.create(largeSrc,smaller,mock,guard);ok(lr.width==600&&lr.height==800,"actual resize geometry for portrait source");ok(Arrays.equals(oriented,Files.readAllBytes(largeSrc.toPath())),"large original unchanged");
            OutputProfile interrupted=new OutputProfile("print",800,80,0);Path abandoned=folder.toPath().resolve("part-"+OutputStore.sourceId(largeSrc)+"-"+interrupted.key());Files.createDirectory(abandoned);Files.write(abandoned.resolve("image.jpg"),new byte[]{1,2});OutputStore.Result resumed=reopened.create(largeSrc,interrupted,mock,guard);ok(resumed.width==600&&resumed.height==800&&!Files.exists(abandoned),"abandoned staging recovered only on retry");
            reopened.clearDerived(guard);ok(reopened.used()==0&&Arrays.equals(bytes,Files.readAllBytes(src.toPath())),"explicit cleanup leaves original");Files.write(src.toPath(),new byte[]{1,2,3,4});rejects(()->reopened.create(src,original,mock,guard),"bad source hash");
        }finally{try(java.util.stream.Stream<Path> walk=Files.walk(root)){for(Path p:(Iterable<Path>)walk.sorted(Comparator.reverseOrder())::iterator)Files.deleteIfExists(p);}}
        System.out.println("PASS output profile, geometry, original passthrough, separate atomic derivative store, idempotence, failure, export and cleanup: "+checks+" assertions (host encoder only)");
    }
}
