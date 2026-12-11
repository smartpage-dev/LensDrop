package app.lensdrop.transfer;
import android.content.Context;
import android.database.Cursor;
import org.json.JSONObject;
import java.nio.file.*;
import java.util.*;

/** Actual SQLite interleaving: preview -> cloud registration -> confirm ticket.
 * The network and Bluetooth are not simulated here; immutable DB state is exercised. */
public final class TicketRegistrationRaceTest {
    private static int n;
    private static final String BASE="https://example.org", S=BASE+"|event-a|device-a", OTHER=BASE+"|event-b|device-b", PRINTER="02:00:00:00:00:01", HASH="a".repeat(64);
    private static String id(){return UUID.randomUUID().toString();}
    private static void yes(boolean b,String what){if(!b)throw new AssertionError(what);n++;}
    private interface Action{void run()throws Exception;}
    private static void reject(Action a)throws Exception{try{a.run();throw new AssertionError("Expected rejection");}catch(IllegalArgumentException|IllegalStateException e){n++;}}
    private static String field(QueueDb q,String sql,String id){try(Cursor c=q.getReadableDatabase().rawQuery(sql,new String[]{id})){if(!c.moveToFirst())throw new AssertionError("missing row");return c.getString(0);}}
    private static void single(QueueDb q,TicketLedger t,String job)throws Exception{
        String token=field(q,"SELECT early_token FROM jobs WHERE id=?",job),url=BASE+InstantQr.path(token),label=TicketProtocol.earlySingleLabel(job),ticket=id(),cloud=id();
        // Registration writes the official ID and label after the operator opens preview.
        q.getWritableDatabase().execSQL("UPDATE jobs SET single_id=?,single_label=?,single_path=?,early_registered=1 WHERE id=?",new Object[]{cloud,"S0042",InstantQr.path(token),job});
        t.create(S,ticket,job,label,url,PRINTER,null);
        JSONObject saved=t.get(S,ticket);yes(saved.getString("guest_url").equals(url),"same guest link");yes(saved.getString("label").equals(label),"paper retains preview label");yes(saved.getString("delivery_id").equals(job),"same local job target");yes(t.claim(S,ticket),"first print claimed");yes(!t.claim(S,ticket),"duplicate claim rejected");t.end(S,ticket,"sent_unconfirmed",null);
        reject(()->t.create(S,id(),job,"S9999",url,PRINTER,null));
        reject(()->t.create(S,id(),job,TicketProtocol.earlySingleLabel(id()),url,PRINTER,null));
        reject(()->t.create(S,id(),job,label,BASE+"/p/"+"f".repeat(32),PRINTER,null));
        reject(()->t.create(OTHER,id(),job,label,url,PRINTER,null));
        String reprint=id();t.create(S,reprint,job,label,url,PRINTER,ticket);yes(t.get(S,reprint).getString("guest_url").equals(url),"same explicit reprint URL");
        yes(field(q,"SELECT state FROM jobs WHERE id=?",job).equals("queued"),"print does not change queued upload");
    }
    public static void main(String[] args)throws Exception{
        Path dir=Files.createTempDirectory("ticket-registration-race");Context ctx=new Context(dir.toString());
        try(QueueDb q=new QueueDb(ctx)){
            WatchLedger w=new WatchLedger(q);w.ensure(S,"Pictures/Event/");TicketLedger t=new TicketLedger(q);
            String usb=id();UsbAutoLedger.admit(q,S,usb,"single",1000,1,false,HASH);single(q,t,usb);
            String uri="content://image/"+id();q.add(S,uri,"WATCH.JPG",1000,2);String watch=field(q,"SELECT id FROM jobs WHERE uri=?",uri);q.getWritableDatabase().execSQL("UPDATE jobs SET early_token=?,state='queued' WHERE id=?",new Object[]{InstantQr.token(),watch});single(q,t,watch);
            String group=w.usbNext(S);JSONObject g=w.group(S,group);String label=g.getString("label"),path=g.getString("guest_path"),url=BASE+path;String capture=id();UsbAutoLedger.admit(q,S,capture,group,1000,3,false,HASH);
            String next=w.usbNext(S);w.cloudGroup(group,path,"G0042");String ticket=id();t.create(S,ticket,group,label,url,PRINTER,null);
            yes(t.get(S,ticket).getString("label").equals(label),"group paper preserves shown label");yes(t.get(S,ticket).getString("guest_url").equals(url),"group URL pinned");yes(w.usbActive(S).equals(next),"receiving group unchanged");yes(field(q,"SELECT delivery_id FROM jobs WHERE id=?",capture).equals(group),"pending photo keeps group");yes(field(q,"SELECT state FROM jobs WHERE id=?",capture).equals("queued"),"group print leaves queued upload");
            reject(()->t.create(S,id(),group,"G9999",url,PRINTER,null));reject(()->t.create(S,id(),group,"Photo 0001",url,PRINTER,null));reject(()->t.create(S,id(),group,label,BASE+"/p/"+"f".repeat(32),PRINTER,null));reject(()->t.create(OTHER,id(),group,label,url,PRINTER,null));
            q.getWritableDatabase().execSQL("UPDATE guest_groups SET state='cancel_pending' WHERE id=?",new Object[]{group});reject(()->t.create(S,id(),group,label,url,PRINTER,null));
        }finally{try(var paths=Files.walk(dir)){for(Path p:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
        System.out.println("PASS ticket registration race: "+n+" assertions (actual SQLite, deterministic interleaving, no Bluetooth)");
    }
}
