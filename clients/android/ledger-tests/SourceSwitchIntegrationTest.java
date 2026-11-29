package app.lensdrop.transfer;
import android.content.Context;
import android.database.Cursor;
import java.nio.file.*;
import java.util.*;
/** SQLite integration checks for explicit watch-folder turnover; does not touch Android MediaStore. */
public final class SourceSwitchIntegrationTest {
    static final String S="cloud|event|photographerA",OTHER="cloud|other|photographerB",A="Pictures/CameraA/",B="DCIM/CameraB/",C="Pictures/Other/";
    static int passed;
    static void ok(boolean b,String reason){if(!b)throw new AssertionError(reason);passed++;System.out.println("PASS "+reason);}
    static void rejects(Runnable a,String reason){boolean failed=false;try{a.run();}catch(IllegalStateException expected){failed=true;}ok(failed,reason);}
    static long count(QueueDb q,String sql){try(Cursor c=q.getReadableDatabase().rawQuery(sql,null)){c.moveToFirst();return c.getLong(0);}}
    public static void main(String[] args)throws Exception {
        Path dir=Files.createTempDirectory("lensdrop-source-switch-");
        try{
            Context c=new Context(dir.toString());String job;
            try(QueueDb q=new QueueDb(c)){
                q.claimSource(S,A);WatchLedger w=new WatchLedger(q);w.ensure(S,A);w.begin(S,A,"media-v1");
                w.exclude(S,"content://photo/old",123,9);w.finishBaseline(S,1);
                q.archivePolicy(S,true);
                w.arrival(S,"content://photo/arrival","PIC.JPG",120,11,false,false);
                q.getWritableDatabase().execSQL("UPDATE watch_items SET stable_since=0 WHERE uri='content://photo/arrival'");
                w.arrival(S,"content://photo/arrival","PIC.JPG",120,11,false,false);
                try(Cursor cur=q.getReadableDatabase().rawQuery("SELECT id FROM jobs WHERE scope=?",new String[]{S})){ok(cur.moveToFirst(),"old upload job exists");job=cur.getString(0);}
                q.rotateSource(S,A,B,false);
                ok(!w.ready(S),"new folder waits for its own baseline");
                ok(B.equals(q.pendingSourceSwitch(S)[1]),"interrupted source change is durable");
                ok(job.equals(q.due(S).id),"old queued upload keeps its immutable job id");
                ok(count(q,"SELECT count(*) FROM watch_items")==2,"old observation/exclusion history preserved");
                rejects(()->q.rotateSource(S,B,C,true),"pending transition cannot be overwritten");
                rejects(()->q.finishSourceSwitch(S,A),"old preference does not finalize new binding");
                q.finishSourceSwitch(S,B);
                ok(q.pendingSourceSwitch(S)==null,"completed preference transition clears journal");
                w.begin(S,B,"media-v1");w.exclude(S,"content://photo/new-folder-existing",123,9);w.finishBaseline(S,1);
                ok(w.ready(S),"new watch baseline can be initialized");
                ok(count(q,"SELECT count(*) FROM watch_items")==3,"new baseline does not delete old source history");
                ok(job.equals(q.due(S).id),"old jobs remain uploadable after source rotation");
                rejects(()->q.claimSource(OTHER,A),"old folder cannot silently be bound to another event");
                rejects(()->q.claimSource(OTHER,B),"new folder cannot silently be bound to another event");
                q.claimSource(S,B);ok(count(q,"SELECT count(*) FROM source_history")==2,"all folder binding history retained");
                q.getWritableDatabase().execSQL("INSERT INTO jobs(id,scope,uri,name,size,modified,state,created,archive_private) VALUES('candidate-old',?,?,?,100,1,'candidate',9,0)",new Object[]{S,"content://photo/old-candidate","OLD.JPG"});
                ok("candidate".equals(q.jobState(S,"candidate-old")),"old unassigned candidate remains under review");
                w.arrival(S,"content://photo/pending","PART.JPG",120,19,true,false);
                rejects(()->q.rotateSource(S,B,A,false),"unsettled image blocks source switch without losing its record");
                ok(B.equals(q.pendingSourceSwitch(S)==null?B:q.pendingSourceSwitch(S)[1]),"blocked switch leaves current source intact");
                q.getWritableDatabase().execSQL("UPDATE watch_items SET disposition='invalid' WHERE scope=? AND uri='content://photo/pending'",new Object[]{S});
                q.rotateSource(S,B,A,true);
                ok("candidate".equals(q.jobState(S,"candidate-old")),"new source archive setting does not auto-upload old candidate");
                q.finishSourceSwitch(S,A);
                ok(!w.ready(S),"return to previous folder also requires new exclusion baseline");
                ok(count(q,"SELECT count(*) FROM jobs WHERE state='queued'")==1,"no duplicate queued upload after returning to old folder");
                ok(count(q,"SELECT count(*) FROM source_history")==2,"source history deduplicated across rotations");
            }
            try(QueueDb reopened=new QueueDb(c)){
                ok(count(reopened,"PRAGMA user_version")==11,"SQLite schema11 persists after restart");
                ok(count(reopened,"SELECT count(*) FROM jobs")==2,"queued and candidate jobs survive restart");
                ok(count(reopened,"SELECT count(*) FROM source_history")==2,"historical bindings survive restart");
            }
            Path legacy=Files.createDirectory(dir.resolve("schema10-fixture"));
            Context oldContext=new Context(legacy.toString());
            try(QueueDb v10=new QueueDb(oldContext)){
                v10.claimSource(S,A);v10.add(S,"content://schema10/retained","RET.JPG",222,9);
                v10.getWritableDatabase().execSQL("DROP TABLE source_switch_pending");
                v10.getWritableDatabase().execSQL("DROP TABLE source_history");
                v10.getWritableDatabase().execSQL("PRAGMA user_version=10");
            }
            try(QueueDb upgraded=new QueueDb(oldContext)){
                ok(count(upgraded,"PRAGMA user_version")==11,"additive migration from actual schema10 table shape");
                ok(count(upgraded,"SELECT count(*) FROM jobs")==1,"schema10 upload retained through schema11 migration");
                ok(count(upgraded,"SELECT count(*) FROM source_history")==1,"old source binding backfilled into history");
                rejects(()->upgraded.claimSource(OTHER,A),"old schema10 folder cannot be assigned to another event");
            }
            System.out.println("SOURCE SWITCH PASS "+passed+" assertions (JVM SQLite bridge; not Android service or device test)");
        }finally{try(var stream=Files.walk(dir)){for(Path x:stream.sorted(Comparator.reverseOrder()).toList())Files.delete(x);}}
    }
}
