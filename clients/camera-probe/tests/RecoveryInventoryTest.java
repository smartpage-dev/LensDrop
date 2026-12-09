package app.lensdrop.cameraprobe;
import java.io.*;import java.nio.file.*;import java.util.*;
public final class RecoveryInventoryTest {
    static int n;static void ok(boolean b){if(!b)throw new AssertionError("inventory check "+n);n++;}
    public static void main(String[] args)throws Exception{Path root=Files.createTempDirectory("inventory-test");try{
        ProbeEnumeration.Item a=new ProbeEnumeration.Item(0x1234,0x10001,ProbeEnumeration.JPEG,1024,"photo\t1.jpg","20261210T101000","x\ny");
        File out=RecoveryInventory.write(root.toFile(),Collections.singletonList(a),()->{});String s=Files.readString(out.toPath());ok(s.contains("incomplete possible"));ok(s.contains("no automatic replay"));ok(s.contains("00001234\t00010001\tphoto 1.jpg\t20261210T101000\tx y\t1024"));
        try{RecoveryInventory.write(root.toFile(),Arrays.asList(a,a),()->{});throw new AssertionError("duplicate accepted");}catch(IOException expected){n++;}ok(Files.readString(out.toPath()).equals(s));
        try{RecoveryInventory.write(root.toFile(),Collections.singletonList(a),()->{throw new IOException("cancel");});throw new AssertionError("cancel ignored");}catch(IOException expected){n++;}ok(Files.readString(out.toPath()).equals(s));
        RecoveryInventory.write(root.toFile(),Collections.emptyList(),()->{});ok(!Files.readString(out.toPath()).contains("photo 1.jpg"));ok(root.toFile().list().length==1);
        for(long quiet:new long[]{2000,5000,10000}){BurstSchedule b=new BurstSchedule(quiet);ok(b.quietMs()==quiet);ok(b.beginStop(0));ok(!b.quiet(1,true));ok(!b.quiet(100,false));ok(!b.quiet(99+quiet,false));ok(b.quiet(100+quiet,false));b.observed(100+quiet,true);ok(!b.quiet(100+quiet+1,false));}
        try{new BurstSchedule(1);throw new AssertionError("invalid quiet");}catch(IllegalArgumentException expected){n++;}
    }finally{try(java.util.stream.Stream<Path> walk=Files.walk(root)){for(Path p:(Iterable<Path>)walk.sorted(Comparator.reverseOrder())::iterator)Files.deleteIfExists(p);}}System.out.println("PASS bounded recovery inventory, atomic replacement, cancellation and drain quiet settings: "+n+" assertions");}
}
