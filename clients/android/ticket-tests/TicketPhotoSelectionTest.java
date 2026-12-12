package app.lensdrop.transfer;
import android.content.Context;
import android.database.Cursor;
import java.nio.file.*;
import java.util.*;
import org.json.JSONObject;
/** Actual SQLite selection and interleaving, not Android bitmap or printer testing. */
public final class TicketPhotoSelectionTest {
    static final String B="https://example.org", S=B+"|event-a|device-a", OTHER=B+"|event-b|device-b", HASH="a".repeat(64);
    static int n; static String id(){return UUID.randomUUID().toString();}
    static void ok(boolean b,String m){if(!b)throw new AssertionError(m);n++;System.out.println("PASS "+m);}
    static String field(QueueDb q,String sql,String id){try(Cursor c=q.getReadableDatabase().rawQuery(sql,new String[]{id})){if(!c.moveToFirst())throw new AssertionError("missing row");return c.getString(0);}}
    static TicketPhotoSelection.Selection find(QueueDb q,String scope,String delivery,String url,String pinned)throws Exception{return TicketPhotoSelection.find(q,scope,delivery,url,pinned);}
    public static void main(String[] args)throws Exception {
        Path dir=Files.createTempDirectory("ticket-photo-selection");
        try(QueueDb q=new QueueDb(new Context(dir.toString()))){
            WatchLedger w=new WatchLedger(q);w.ensure(S,"Pictures/Event/");
            String a=id(),b=id();UsbAutoLedger.admit(q,S,a,"single",1000,1,true,HASH);UsbAutoLedger.admit(q,S,b,"single",1000,2,false,HASH);
            String path=InstantQr.path(field(q,"SELECT early_token FROM jobs WHERE id=?",a)),url=B+path;
            TicketPhotoSelection.Selection pin=find(q,S,a,url,null);ok(pin!=null&&pin.job.equals(a),"Single uses its own USB job before optimized preparation");
            ok(find(q,S,b,url,null)==null,"Other photo identity never substitutes");ok(find(q,OTHER,a,url,null)==null,"Other scope never substitutes");
            String cloud=id();q.getWritableDatabase().execSQL("UPDATE jobs SET single_id=?,single_path=?,single_label=? WHERE id=?",new Object[]{cloud,path,"S0015",a});
            UsbAutoLedger.ready(q,S,a,100,HASH);ok(pin.same(find(q,S,a,url,a)),"USB derivative readiness leaves original pin valid");ok(pin.same(find(q,S,cloud,url,a)),"Official Single ID resolves same capture");
            String g=w.usbNext(S),p1=id(),p2=id();UsbAutoLedger.admit(q,S,p1,g,1000,3,false,HASH);UsbAutoLedger.admit(q,S,p2,g,1000,4,false,HASH);String gu=B+w.group(S,g).getString("guest_path");
            TicketPhotoSelection.Selection group=find(q,S,g,gu,null);ok(group!=null&&group.job.equals(p2),"Group chooses latest assigned photo only");
            String next=w.usbNext(S),n1=id();UsbAutoLedger.admit(q,S,n1,next,1000,5,false,HASH);ok(group.same(find(q,S,g,gu,p2)),"Next group does not alter pinned photo");
            String p3=id();UsbAutoLedger.admit(q,S,p3,g,1000,6,false,HASH);ok(find(q,S,g,gu,null).job.equals(p3),"New preview may choose latest group photo");ok(group.same(find(q,S,g,gu,p2)),"Existing preview still pins previous photo");
            ok(find(q,S,g,B+"/p/"+"f".repeat(32),null)==null,"Wrong group URL rejected");
            q.getWritableDatabase().execSQL("UPDATE jobs SET delivery_id=? WHERE id=?",new Object[]{next,p2});ok(!group.same(find(q,S,g,gu,p2)),"Moved photo rejected before print");
            q.getWritableDatabase().execSQL("UPDATE guest_groups SET state='cancel_pending' WHERE id=?",new Object[]{g});ok(find(q,S,g,gu,null)==null,"Cancelled group never supplies photo");
            String u="content://image/"+id();q.add(S,u,"WATCH.JPG",1000,7);String j=field(q,"SELECT id FROM jobs WHERE uri=?",u),token=InstantQr.token();q.getWritableDatabase().execSQL("UPDATE jobs SET early_token=?,sha=? WHERE id=?",new Object[]{token,HASH,j});String wu=B+InstantQr.path(token);
            TicketPhotoSelection.Selection watch=find(q,S,j,wu,null);ok(watch!=null&&watch.job.equals(j),"Watch Folder source uses same exact Single target");
            q.getWritableDatabase().execSQL("UPDATE jobs SET sha=? WHERE id=?",new Object[]{"b".repeat(64),j});ok(!watch.same(find(q,S,j,wu,j)),"Mutable source hash change invalidates pin");
            q.getWritableDatabase().execSQL("UPDATE jobs SET state='retired_local' WHERE id=?",new Object[]{j});ok(find(q,S,j,wu,null)==null,"Retired photo never selected");
            ok(w.usbActive(S).equals(next),"Preview does not change receiving group");
        }finally{try(var paths=Files.walk(dir)){for(Path p:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
        System.out.println("PASS "+n+" ticket photo selection assertions (SQLite bridge)");
    }
}
