package app.lensdrop.cameraprobe;
import java.io.*;import java.nio.file.*;import java.util.*;import java.util.zip.*;
public final class AutoIntakeTest {
 static int n;static void ok(boolean b){if(!b)throw new AssertionError("auto check "+(n+1));n++;}
 interface Task {void run()throws Exception;} static void fail(Task t)throws Exception{try{t.run();throw new AssertionError("expected failure");}catch(IOException e){n++;}}
 static PtpWire.Event ev(int code,int h){return new PtpWire.Event(code,-1,new int[]{h});}
 static AutoIntake.Outcome outcome(AutoIntake.State state,String msg){return new AutoIntake.Outcome(state,null,msg);}
 static void run(Path path)throws Exception{
   File journals=path.resolve("journals").toFile(),pics=path.resolve("pics").toFile();ok(pics.mkdir());
   byte[] jpeg=MpfIndexTest.make(java.nio.ByteOrder.LITTLE_ENDIAN,true,6).bytes;
   File temp=path.resolve("initial.part").toFile();Files.write(temp.toPath(),jpeg);File saved=CopyVerifier.commit(temp,pics,jpeg.length);
   int[] calls={0},waits={0},updates={0};Map<Integer,Integer> attempts=new HashMap<>();
   try(AutoJournal journal=AutoJournal.begin(journals,"test-commit")){
     AutoIntake intake=new AutoIntake(journal,new AutoIntake.Source(){public AutoIntake.Outcome attempt(int h)throws IOException{calls[0]++;int tries=attempts.merge(h,1,Integer::sum);if(h==2&&tries<3)return outcome(AutoIntake.State.NOT_READY,"not ready");if(h==3)return outcome(AutoIntake.State.SKIPPED,"folder");if(h==4)return outcome(AutoIntake.State.REJECTED,"invalid JPEG");if(h==5)return outcome(AutoIntake.State.NOT_READY,"unavailable");if(h==6)return new AutoIntake.Outcome(AutoIntake.State.DUPLICATE,saved,"");return new AutoIntake.Outcome(AutoIntake.State.SAVED,saved,"");}public void retryWait(){waits[0]++;}},(s,r)->updates[0]++);
     intake.event(ev(0xc108,1),false);intake.event(ev(0xc109,9),true);ok(calls[0]==0&&intake.preArm==1);intake.arm();intake.event(ev(0xc108,1),false);ok(calls[0]==0);intake.event(ev(0xc108,2),true);ok(intake.saved==1&&attempts.get(2)==3&&waits[0]==2&&intake.pending==0);intake.event(ev(0xc108,2),true);ok(calls[0]==3&&intake.duplicateEvents==2);intake.event(ev(0xc108,3),true);intake.event(ev(0xc108,4),true);intake.event(ev(0xc108,5),true);intake.event(ev(0xc108,6),true);intake.event(ev(0x4002,7),true);ok(intake.observed==5&&intake.saved==1&&intake.rejected==2&&intake.skipped==1&&intake.duplicates==1&&waits[0]==4&&intake.pending==0);ok(updates[0]==11);journal.record("END","-",intake.summary());
   }
   AutoJournal.Summary s=AutoJournal.inspect(journals);ok(s.runs==1&&s.interrupted==0&&s.pending==0&&s.saved==1&&s.duplicates==1&&s.rejected==2&&s.skipped==1&&s.unarmed==1);
   File interrupted;try(AutoJournal j=AutoJournal.begin(journals,"test")){interrupted=j.file;AutoIntake intake=new AutoIntake(j,new AutoIntake.Source(){public AutoIntake.Outcome attempt(int h)throws IOException{throw new IOException("USB disconnected");}public void retryWait(){}},(st,r)->{});intake.arm();fail(()->intake.event(ev(0xc108,44),true));ok(intake.pending==1);j.record("GAP","-","disconnect");}
   s=AutoJournal.inspect(journals);ok(s.runs==2&&s.pending==1&&s.interrupted==1&&s.gaps==1);
   // Truncated terminal line is not replayed or counted as accepted.
   Files.writeString(interrupted.toPath(),"123\tSAVED\t0000002c\t"+saved.getName(),StandardOpenOption.APPEND);s=AutoJournal.inspect(journals);ok(s.pending==1&&s.saved==1&&s.interrupted==1);
   // A new run is independent: old opaque handle is not replayed; bytes dedup across sessions.
   try(AutoJournal j=AutoJournal.begin(journals,"new")){int[] fresh={0};AutoIntake a=new AutoIntake(j,new AutoIntake.Source(){public AutoIntake.Outcome attempt(int h){fresh[0]++;return new AutoIntake.Outcome(AutoIntake.State.DUPLICATE,saved,"");}public void retryWait(){}},(st,r)->{});a.arm();ok(fresh[0]==0);a.event(ev(0xc108,44),false);ok(fresh[0]==0);a.event(ev(0xc108,45),true);ok(fresh[0]==1&&a.duplicates==1);j.record("END","-","finished");}
   s=AutoJournal.inspect(journals);ok(s.runs==3&&s.interrupted==1&&s.pending==1&&s.duplicates==2);
   ByteArrayOutputStream zip=new ByteArrayOutputStream();CandidateArchive.write(CandidateArchive.list(pics),zip,()->{},AutoJournal.list(journals));Set<String> names=new HashSet<>();try(ZipInputStream in=new ZipInputStream(new ByteArrayInputStream(zip.toByteArray()))){ZipEntry e;while((e=in.getNextEntry())!=null){names.add(e.getName());if(e.getName().startsWith("candidates/"))ok(Arrays.equals(jpeg,in.readAllBytes()));}}ok(names.size()==5&&names.contains("manifest.tsv")&&names.contains("journals/"+interrupted.getName()));
   // 30-notification controlled run; fake adapter only, no physical camera or Android decoder.
   try(AutoJournal j=AutoJournal.begin(journals,"thirty")){AutoIntake a=new AutoIntake(j,new AutoIntake.Source(){public AutoIntake.Outcome attempt(int h)throws IOException{byte[] photo=MpfIndexTest.jpeg(h,64);File part=File.createTempFile("fake-",".part",pics);Files.write(part.toPath(),photo);File stored=CopyVerifier.commit(part,pics,photo.length);return new AutoIntake.Outcome(AutoIntake.State.SAVED,stored,"");}public void retryWait(){}},(st,r)->{});a.arm();for(int h=100;h<130;h++){a.event(ev(0xc108,h),true);a.event(ev(0xc108,h),true);}ok(a.observed==30&&a.saved==30&&a.duplicateEvents==30&&a.pending==0);j.record("END","-","finished");}
   s=AutoJournal.inspect(journals);ok(s.saved==31&&s.runs==4&&s.interrupted==1);ok(CandidateArchive.list(pics).size()==31);ok(Arrays.equals(Files.readAllBytes(saved.toPath()),jpeg));
 }
 public static void main(String[] args)throws Exception{Path path=Files.createTempDirectory("probe-auto-test");try{run(path);}finally{try(java.util.stream.Stream<Path> walk=Files.walk(path)){for(Path p:(Iterable<Path>)walk.sorted(Comparator.reverseOrder())::iterator)Files.deleteIfExists(p);}}System.out.println("PASS automatic controller, retry, journal recovery, export: "+n+" assertions");}
}
