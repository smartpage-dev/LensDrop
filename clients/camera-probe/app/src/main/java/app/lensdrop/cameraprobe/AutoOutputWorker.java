package app.lensdrop.cameraprobe;

import android.content.SharedPreferences;
import java.io.*;
import java.util.*;
import java.util.concurrent.locks.ReentrantLock;

/** Process-wide exclusive derivative writer. USB operations never acquire this lock. */
final class AutoOutputWorker {
    static final ReentrantLock LEASE=new ReentrantLock();
    static AutoOutputQueue.Policy readPolicy(SharedPreferences prefs){
        AutoOutputQueue.Mode m=AutoOutputQueue.Mode.valueOf(prefs.getString("mode","ORIGINAL"));
        return new AutoOutputQueue.Policy(m,m==AutoOutputQueue.Mode.ORIGINAL?null:AutoOutputQueue.parseProfile(prefs.getString("delivery","2400:85:0"),"delivery"),m==AutoOutputQueue.Mode.ORIGINAL?null:AutoOutputQueue.parseProfile(prefs.getString("print","-"),"print"));
    }
    static boolean large(AutoOutputQueue.Job j){return j.policy.delivery.edge>3000||(j.policy.print!=null&&j.policy.print.edge>3000);}
    static String processNext(File base,Set<String> deferred,JpegStructure.Check guard)throws IOException{
        if(!LEASE.tryLock())return "Output worker busy";
        try{guard.check();AutoOutputQueue q=new AutoOutputQueue(base,AndroidOutputDurability::syncDirectory);List<AutoOutputQueue.Job> jobs=q.list();int waiting=0;
            for(AutoOutputQueue.Job j:jobs){if(!q.needsWork(j))continue;waiting++;if(deferred.contains(j.id)||large(j))continue;
                try{List<OutputStore.Result> ready=q.process(j,AndroidOutputEncoder::new,guard);return "Processed "+j.id.substring(0,12)+" · "+ready.size()+" optimized copy/copies · originals retained until SD proof";}
                catch(IOException|RuntimeException e){try{guard.check();deferred.add(j.id);}catch(IOException paused){return "Output paused by acquisition/resource priority; will resume.";}return "Output deferred "+j.id.substring(0,12)+": "+e.getMessage()+". Original retained; retry from desk.";}}
            return "Automatic output jobs: "+jobs.size()+" · "+waiting+" awaiting processing (offline/retry if needed)";
        }finally{LEASE.unlock();}
    }
}
