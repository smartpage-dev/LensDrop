package app.lensdrop.cameraprobe;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Host tests of queue ordering, cancellation policy timing, readiness credit and durable failure boundaries.
 * These do not emulate UsbRequest cancellation or the physical camera's event buffer. */
public final class BurstQueueTest {
    static int n;static void ok(boolean v){if(!v)throw new AssertionError("burst check "+(n+1));n++;}
    static PtpWire.Event ev(int h){return new PtpWire.Event(0xc108,-1,new int[]{h});}
    public static void main(String[] args)throws Exception{
        BurstSchedule b=new BurstSchedule();
        ok(!b.service(0,false));ok(b.pollMs(false)==250&&b.pollMs(true)==80);
        b.startCollect(100);b.observed(110,true);ok(!b.service(179,true));b.pollTimeout();ok(b.service(180,true));ok(!b.service(180,false));b.afterService();
        b.startCollect(200);for(int i=0;i<15;i++)b.observed(201+i,true);ok(!b.service(216,true));b.observed(217,false);ok(b.service(217,true));b.afterService();
        b.startCollect(300);ok(!b.service(479,true));ok(b.service(480,true));b.afterService();
        ok(b.beginStop(1000));ok(!b.beginStop(1001));ok(!b.quiet(1000,true));ok(!b.quiet(2500,false));ok(!b.quiet(4499,false));ok(b.quiet(4500,false));
        b.observed(4500,true);ok(!b.quiet(4501,false));ok(b.quiet(6501,false));b.afterService();ok(!b.quiet(8000,false));ok(b.quiet(10000,false));ok(!b.capReached(300999)&&b.capReached(301000));
        ok(BurstSchedule.remainingDelay(500,-1,100)==500);ok(BurstSchedule.remainingDelay(500,200,100)==500);ok(BurstSchedule.remainingDelay(500,100,100)==500);ok(BurstSchedule.remainingDelay(500,100,350)==250);ok(BurstSchedule.remainingDelay(500,100,600)==0);ok(BurstSchedule.remainingDelay(500,100,10000)==0);
        Path dir=Files.createTempDirectory("burst-test-");try{
            File jdir=dir.resolve("journals").toFile(),pics=dir.resolve("pics").toFile();ok(pics.mkdir());
            List<Integer> prepared=new ArrayList<>(),processed=new ArrayList<>();Set<Integer> retained=new HashSet<>();
            try(AutoJournal j=AutoJournal.begin(jdir,"test")){
                AutoIntake a=new AutoIntake(j,new AutoIntake.Source(){
                    @Override public void prepare(int h){prepared.add(h);retained.add(h);ok(retained.size()<=4);}
                    @Override public AutoIntake.Outcome attempt(int h)throws IOException{processed.add(h);retained.remove(h);byte[] bytes=MpfIndexTest.jpeg(h,64);File part=File.createTempFile("part-",".part",pics);Files.write(part.toPath(),bytes);return new AutoIntake.Outcome(AutoIntake.State.SAVED,CopyVerifier.commit(part,pics,bytes.length),"readinessWaitMs=0");}
                    @Override public void retryWait(){}
                },(st,r)->{});
                a.observe(ev(1),false);a.arm();a.observe(ev(1),false);
                for(int h=100;h<130;h++){a.observe(ev(h),true);a.observe(ev(h),true);}ok(a.pending==30&&a.maxPending==30&&a.saved==0&&processed.isEmpty()&&prepared.isEmpty());
                AutoJournal.Summary before=AutoJournal.inspect(jdir);ok(before.pending==30&&before.interrupted==1);
                a.prepareWindow(4);ok(prepared.equals(Arrays.asList(100,101,102,103)));a.prepareWindow(4);ok(prepared.size()==4);
                while(a.hasPending()){a.prepareWindow(4);a.processNext();}
                ok(a.saved==30&&a.pending==0&&a.duplicateEvents==31&&processed.size()==30&&prepared.equals(processed));for(int i=0;i<30;i++)ok(processed.get(i)==100+i);
                j.record("END","-","quiet; pending=0");
            }
            ok(CandidateArchive.list(pics).size()==30);AutoJournal.Summary after=AutoJournal.inspect(jdir);ok(after.saved==30&&after.pending==0&&after.interrupted==0);
            try(AutoJournal j=AutoJournal.begin(jdir,"gap")){
                AutoIntake a=new AutoIntake(j,new AutoIntake.Source(){public AutoIntake.Outcome attempt(int h)throws IOException{throw new IOException("simulated detach");}public void retryWait(){}},(st,r)->{});a.arm();for(int h=50;h<55;h++)a.observe(ev(h),true);try{a.processNext();throw new AssertionError("must refuse");}catch(IOException expected){n++;}ok(a.pending==5&&a.hasPending());j.record("GAP","-","USB detach");
            }
            after=AutoJournal.inspect(jdir);ok(after.pending==5&&after.interrupted==1&&after.saved==30);
            try(AutoJournal j=AutoJournal.begin(jdir,"new session")){
                AutoIntake a=new AutoIntake(j,new AutoIntake.Source(){public AutoIntake.Outcome attempt(int h){throw new AssertionError("stale replay");}public void retryWait(){}},(st,r)->{});a.arm();ok(!a.hasPending());a.processNext();a.observe(ev(50),false);ok(!a.hasPending());j.record("END","-","no replay");
            }
            after=AutoJournal.inspect(jdir);ok(after.pending==5&&after.interrupted==1);
        }finally{try(java.util.stream.Stream<Path> walk=Files.walk(dir)){for(Path p:(Iterable<Path>)walk.sorted(Comparator.reverseOrder())::iterator)Files.deleteIfExists(p);}}
        System.out.println("PASS burst scheduling, durable FIFO, readiness wait credit, gap and no-replay: "+n+" assertions");
    }
}
