package app.lensdrop.cameraprobe;
import java.io.*;import java.nio.file.*;import java.util.*;import java.util.zip.*;
public final class CandidateArchiveTest {
    static int n;static void ok(boolean pass){if(!pass)throw new AssertionError("check "+(n+1));n++;}
    public static void main(String[] args)throws Exception{Path dir=Files.createTempDirectory("candidate-archive-test");try{
        File temp=dir.resolve("test.part").toFile();byte[] a=MpfIndexTest.make(java.nio.ByteOrder.LITTLE_ENDIAN,true,6).bytes;Files.write(temp.toPath(),a);File fa=CopyVerifier.commit(temp,dir.toFile(),a.length);byte[] b=MpfIndexTest.jpeg(32,24);Files.write(temp.toPath(),b);File fb=CopyVerifier.commit(temp,dir.toFile(),b.length);Files.write(dir.resolve("ignored.bin"),a);Files.write(dir.resolve("ignored.part"),b);
        List<File> files=CandidateArchive.list(dir.toFile());ok(files.size()==2&&CandidateArchive.check(files)==a.length+b.length);ByteArrayOutputStream out=new ByteArrayOutputStream();CandidateArchive.write(files,out,()->{});Map<String,byte[]> got=new HashMap<>();try(ZipInputStream z=new ZipInputStream(new ByteArrayInputStream(out.toByteArray()))){ZipEntry e;while((e=z.getNextEntry())!=null)got.put(e.getName(),z.readAllBytes());}
        ok(got.size()==3);ok(Arrays.equals(got.get("candidates/"+fa.getName()),a));ok(Arrays.equals(got.get("candidates/"+fb.getName()),b));ok(new String(got.get("manifest.tsv"),java.nio.charset.StandardCharsets.UTF_8).contains(fa.getName()));ok(Arrays.equals(Files.readAllBytes(fa.toPath()),a));
        try{CandidateArchive.write(files,new ByteArrayOutputStream(),()->{throw new IOException("cancelled");});throw new AssertionError();}catch(IOException expected){n++;}
        byte[] changed=a.clone();changed[changed.length-1]^=1;Files.write(fa.toPath(),changed);try{CandidateArchive.write(files,new ByteArrayOutputStream(),()->{});throw new AssertionError();}catch(IOException expected){n++;}
        System.out.println("PASS candidate ZIP export: "+n+" assertions");
    }finally{try(java.util.stream.Stream<Path> walk=Files.walk(dir)){for(Path p:(Iterable<Path>)walk.sorted(Comparator.reverseOrder())::iterator)Files.deleteIfExists(p);}}}
}
