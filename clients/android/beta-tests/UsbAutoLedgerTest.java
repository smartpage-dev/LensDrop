package app.lensdrop.transfer;
import android.content.Context;
import android.database.Cursor;
import java.nio.file.*;
import java.util.*;
import java.io.IOException;
public final class UsbAutoLedgerTest {
 static final String S="event-device-a",T="event-device-b",H="a".repeat(64),J="b".repeat(64);static int checks;
 static String id(){return UUID.randomUUID().toString();}
 static void ok(boolean b,String msg){if(!b)throw new AssertionError(msg);checks++;}
 static String get(QueueDb q,String sql,String id){try(Cursor c=q.getReadableDatabase().rawQuery(sql,new String[]{id})){return c.moveToFirst()?c.getString(0):null;}}
 static void no(Action a)throws Exception{try{a.run();throw new AssertionError("Expected rejection");}catch(IOException|IllegalStateException expected){checks++;}}
 interface Action{void run()throws Exception;}
 public static void main(String[] args)throws Exception{Path dir=Files.createTempDirectory("usb-auto");Context ctx=new Context(dir.toString());String a=id(),b=id(),c=id(),g1,g2,token;
 try(QueueDb q=new QueueDb(ctx)){
  WatchLedger w=new WatchLedger(q);w.ensure(S,"Pictures/Event/");w.reserve(S,"group");for(int i=0;i<w.toSync(S).length();){var j=w.toSync(S).getJSONObject(0);w.cloudGroup(j.getString("id"),"/p/"+id().replace("-",""));}String legacy=w.nextGroup(S);
  g1=w.usbNext(S);ok(w.active(S).equals(legacy),"legacy receiver unchanged");ok(w.usbActive(S).equals(g1),"USB group current");ok(w.group(S,g1).getString("guest_path").matches("/p/[a-f0-9]{32}"),"early group QR");ok(w.usbToSync(S).length()==1,"USB group registration queued");ok(w.toSync(S).length()==0,"legacy registration excludes USB");no(()->w.resume(S,g1));
  UsbAutoLedger.admit(q,S,a,g1,1000,1,false,H);token=get(q,"SELECT early_token FROM jobs WHERE id=?",a);ok(token.matches("[a-f0-9]{32}"),"early single token");ok(q.due(S)==null&&q.dueUsb(S)==null,"source separation and preissue required");
  g2=w.usbNext(S);ok(w.usbActive(S).equals(g2)&&!g1.equals(g2),"next group independent");ok(get(q,"SELECT delivery_id FROM jobs WHERE id=?",a).equals(g1),"old queued job remains in first group");
  UsbAutoLedger.admit(q,S,a,g1,1000,1,false,H);ok(token.equals(get(q,"SELECT early_token FROM jobs WHERE id=?",a)),"replay same identity");no(()->UsbAutoLedger.admit(q,S,a,g2,1000,1,false,H));no(()->UsbAutoLedger.admit(q,T,a,g1,1000,1,false,H));no(()->UsbAutoLedger.admit(q,S,id(),legacy,1000,1,false,H));
  UsbAutoLedger.admit(q,S,b,g2,2000,2,true,H);UsbAutoLedger.admit(q,S,c,"single",3000,3,false,H);ok(get(q,"SELECT delivery_id FROM jobs WHERE id=?",c)==null,"single no group membership");ok(get(q,"SELECT state FROM jobs WHERE id=?",b).equals("usb_preparing"),"optimized bytes not registered prematurely");
  UsbAutoLedger.ready(q,S,b,800,J);UsbAutoLedger.ready(q,S,b,800,J);no(()->UsbAutoLedger.ready(q,S,b,900,H));ok(get(q,"SELECT sha FROM jobs WHERE id=?",b).equals(J),"final variant identity immutable");
  q.getWritableDatabase().execSQL("UPDATE jobs SET early_registered=1 WHERE id=?",new Object[]{a});ok(q.dueUsb(S).id.equals(a),"eligible once preissued");ok(q.due(S)==null,"legacy worker cannot claim USB");
  q.state(a,"uploading",null,0,0);q.recover();ok(get(q,"SELECT state FROM jobs WHERE id=?",a).equals("uploading"),"legacy recovery does not steal USB");q.recoverUsb(S);ok(q.dueUsb(S).id.equals(a),"USB restart recovers same job");
  ok(q.snapshot(S,false).getJSONObject("production").getLong("received")==0,"legacy drain excludes USB");ok(q.snapshot(S).getJSONObject("production").getLong("received")==3,"shared diagnostic counts");ok(w.usbHistory(S).length()==2&&w.history(S,0).length()==1,"history isolated");
  String originalGroupPath=w.group(S,g1).getString("guest_path"),extra=id();
  ok(w.usbResume(S,g1).equals(g1)&&w.usbActive(S).equals(g1),"resume prior USB receiver");
  UsbAutoLedger.admit(q,S,extra,g1,1600,4,false,H);
  ok(get(q,"SELECT delivery_id FROM jobs WHERE id=?",b).equals(g2),"other group remains pinned during resume");
  ok(get(q,"SELECT delivery_id FROM jobs WHERE id=?",extra).equals(g1),"new capture appends to original group");
  ok(w.group(S,g1).getString("guest_path").equals(originalGroupPath),"original group QR unchanged");
  no(()->w.usbResume(T,g1));no(()->w.usbResume(S,legacy));no(()->w.usbResume(S,id()));
  ok(w.usbActive(S).equals(g1)&&w.active(S).equals(legacy),"invalid resumes and legacy receiver isolated");
  ok(w.usbResume(S,g2).equals(g2),"return to second group");
 }
 try(QueueDb q=new QueueDb(ctx)){WatchLedger w=new WatchLedger(q);ok(w.usbActive(S).equals(g2),"restart receiver persisted");ok(w.usbActive(T)==null,"scope isolated");ok(get(q,"SELECT early_token FROM jobs WHERE id=?",a).equals(token),"restart QR token stable");ok(get(q,"SELECT delivery_id FROM jobs WHERE id=?",a).equals(g1),"restart prior group pinned");ok(q.dueUsb(T)==null,"other event no jobs");}
 finally{try(var paths=Files.walk(dir)){for(Path p:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
 System.out.println("PASS USB automatic shared SQLite ledger: "+checks+" assertions");
 }
}
