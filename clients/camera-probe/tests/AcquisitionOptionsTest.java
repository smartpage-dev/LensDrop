package app.lensdrop.cameraprobe;
import java.io.*;import java.nio.file.*;import java.util.*;
public final class AcquisitionOptionsTest {
 static int n;static void ok(boolean b){if(!b)throw new AssertionError("policy "+(n+1));n++;}
 interface Task{void run()throws Exception;}static void reject(Task t)throws Exception{try{t.run();throw new AssertionError("expected refusal");}catch(IOException e){n++;}}
 public static void main(String[] args)throws Exception{
  ok(AcquisitionOptions.delay(true,1)==500);ok(AcquisitionOptions.delay(true,2)==2000);ok(AcquisitionOptions.delay(true,3)==2000);ok(AcquisitionOptions.delay(false,1)==2000);
  ok(AcquisitionOptions.sameCamera("S9-abc","S9-abc"));ok(!AcquisitionOptions.sameCamera(null,null));ok(!AcquisitionOptions.sameCamera("",""));ok(!AcquisitionOptions.sameCamera("0000","0000"));ok(!AcquisitionOptions.sameCamera("unknown","unknown"));ok(!AcquisitionOptions.sameCamera("S9-abc","S9-xyz"));ok(!AcquisitionOptions.sameCamera("S9-abc",null));
  ok(Arrays.equals(AcquisitionOptions.storageCandidates("DC-S9","2.1",new int[]{0x10000}),new int[]{0x10001,0x10000}));ok(Arrays.equals(AcquisitionOptions.storageCandidates("DC-S9","2.2",new int[]{0x10000}),new int[]{0x10000}));ok(Arrays.equals(AcquisitionOptions.storageCandidates("DC-S5M2X","2.1",new int[]{0x10000}),new int[]{0x10000}));ok(Arrays.equals(AcquisitionOptions.storageCandidates("DC-S9","2.1",new int[]{0x10001}),new int[]{0x10001}));ok(AcquisitionOptions.storageCandidates("DC-S9","2.1",null)==null);ok(AcquisitionOptions.storageCandidates("DC-S9","2.1",new int[]{0x10000,2,3,4}).length==4);
  long M=AcquisitionOptions.MIB;ok(AcquisitionOptions.capacity(777)==512);ok(AcquisitionOptions.capacity(2048)==2048);AcquisitionOptions.checkCapacity(250*M,9,6*M,256,200*M);n++;reject(()->AcquisitionOptions.checkCapacity(250*M,9,7*M,256,200*M));reject(()->AcquisitionOptions.checkCapacity(0,1000,4,512,200*M));reject(()->AcquisitionOptions.checkCapacity(0,0,64*M+1,2048,300*M));reject(()->AcquisitionOptions.checkCapacity(0,0,10*M,512,130*M));AcquisitionOptions.checkCapacity(1700*M,500,8*M,2048,400*M);n++;
  Path dir=Files.createTempDirectory("alpha21-policy-");try{
   try(AutoJournal j=AutoJournal.begin(dir.toFile(),"test")){j.record("CONFIG","-","fast500");j.record("RESOURCE","-","batteryPct=80");j.record("ARMED","-","armed");j.record("PENDING",123,"fresh");j.record("TRY",123,"attempt");j.record("SAVED",123,"hash");j.record("METRIC",123,"observedToTerminalMs=1000");j.record("END","-","finished");}
   try(AutoJournal j=AutoJournal.begin(dir.toFile(),"test")){j.record("CONFIG","-","manual");j.record("PENDING",123,"current-session selection");j.record("TRY",123,"manual");j.record("MANUAL_SAVED",123,"hash");j.record("END","-","finished");}
   AutoJournal.Summary sum=AutoJournal.inspect(dir.toFile());ok(sum.saved==1&&sum.manualSaved==1&&sum.interrupted==0&&sum.pending==0);
  }finally{try(java.util.stream.Stream<Path> all=Files.walk(dir)){for(Path p:(Iterable<Path>)all.sorted(Comparator.reverseOrder())::iterator)Files.deleteIfExists(p);}}
  System.out.println("PASS acquisition settings, reconnect identity, logical recovery and journal compatibility: "+n+" assertions");
 }
}
