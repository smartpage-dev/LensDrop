package app.lensdrop.transfer;

import android.content.Context;
import app.lensdrop.transfer.usb.UsbSavedWork;
import app.lensdrop.transfer.usb.UsbDiagnostics;
import app.lensdrop.transfer.usb.UsbDiagnostics.Flow;
import android.database.Cursor;
import android.os.SystemClock;
import java.util.*;

/** Service/recovery adapter for existing durable ledgers, not a second network dispatcher. */
final class SavedTransferCoordinator {
    private long wakeAt,seenEpoch=-1;
    private final UploadEngine engine;private final Config config;private final String scope,base,iv,secret;private final UsbSavedWork work;private final Context context;private final java.util.function.BooleanSupplier alive;
    SavedTransferCoordinator(Context context,UploadEngine engine){this(context,engine,()->true);}
    SavedTransferCoordinator(Context context,UploadEngine engine,java.util.function.BooleanSupplier alive){this.alive=alive;this.context=context.getApplicationContext();this.engine=engine;config=engine.config;scope=config.get("scope");base=config.get("base");iv=config.get("iv");secret=config.get("secret");work=new UsbSavedWork(context,scope);}
    boolean current(){return scope.equals(config.get("scope"))&&base.equals(config.get("base"))&&iv.equals(config.get("iv"))&&secret.equals(config.get("secret"));}
    boolean tick(){if(!alive.getAsBoolean()||!UsbTransferControl.requested(config)||!current()||engine.stopped||!config.get("test_only").isEmpty())return false;
        long epoch=SavedMediaWake49.epoch(),elapsed=SystemClock.elapsedRealtime();if(epoch==seenEpoch&&elapsed<wakeAt)return false;seenEpoch=epoch;
        MediaWorkGuard guard=()->{if(!alive.getAsBoolean()||engine.stopped||!current()||!UsbTransferControl.requested(config)||!config.get("test_only").isEmpty())throw new MediaWorkGuard.Deferred();};
        boolean did=false;try{did=work.step(guard,new UsbSavedWork.Ledger(){
            public Map<String,String> states(){Map<String,String> result=new HashMap<>();try(Cursor c=engine.queue.getReadableDatabase().rawQuery("SELECT id,state FROM jobs WHERE scope=? AND uri LIKE 'lensdrop-usb://capture/%'",new String[]{scope})){while(c.moveToNext())result.put(c.getString(0),c.getString(1));}return result;}
            public void admit(String id,String target,long bytes,long time,boolean prepare,String hash)throws Exception{guard.check();UsbAutoLedger.admit(engine.queue,scope,id,target,bytes,time,prepare,hash);}
            public void ready(String id,long bytes,String hash)throws Exception{guard.check();UsbAutoLedger.ready(engine.queue,scope,id,bytes,hash);}
            public boolean transfer(MediaWorkGuard g)throws Exception{if(!pending())return false;long start=SystemClock.elapsedRealtime();UsbDiagnostics.flow(context,scope,Flow.AUTO_MEDIA_START,0,0);try{boolean did=engine.tickUsb(g);UsbDiagnostics.flow(context,scope,Flow.AUTO_MEDIA_END,SystemClock.elapsedRealtime()-start,did?1:0);return did;}catch(MediaWorkGuard.Deferred e){UsbDiagnostics.flow(context,scope,Flow.AUTO_MEDIA_DEFERRED,SystemClock.elapsedRealtime()-start,0);throw e;}catch(Exception e){UsbDiagnostics.flow(context,scope,Flow.AUTO_MEDIA_ERROR,SystemClock.elapsedRealtime()-start,0);throw e;}}
        });return did;}catch(MediaWorkGuard.Deferred e){return false;}catch(Exception e){config.status("Saved USB queue needs inspection; originals retained.");return false;}finally{wakeAt=SystemClock.elapsedRealtime()+(did?0:SavedMediaWake49.idleDelay(System.currentTimeMillis(),nextAutoDue(),config.prefs.getLong("cooldown",0)));}}
    private boolean pending(){if(System.currentTimeMillis()<config.prefs.getLong("cooldown",0))return false;String now=Long.toString(System.currentTimeMillis());try(Cursor c=engine.queue.getReadableDatabase().rawQuery("SELECT 1 FROM jobs WHERE scope=? AND uri LIKE 'lensdrop-usb://capture/%' AND ((state IN ('queued','retry','uploading') AND early_registered=1 AND next_try<=?) OR ((early_registered=0 AND state NOT IN ('usb_preparing','retired_local','skipped') OR early_registered=1 AND state='uploaded') AND early_next<=?) OR (state='uploaded' AND early_registered=2 AND delivery_id IS NOT NULL AND delivery_synced=0 AND delivery_next<=?)) LIMIT 1",new String[]{scope,now,now,now})){if(c.moveToFirst())return true;return new WatchLedger(engine.queue).usbToSync(scope).length()>0;}catch(Exception e){return false;}}
    private long nextAutoDue(){try{
        // Keep the three durable deadlines independent; never wake a retired or skipped source.
        String sql="SELECT MIN(due) FROM (SELECT next_try AS due FROM jobs WHERE scope=? AND uri LIKE 'lensdrop-usb://capture/%' AND state IN ('queued','retry','uploading') AND early_registered=1 UNION ALL SELECT early_next FROM jobs WHERE scope=? AND uri LIKE 'lensdrop-usb://capture/%' AND ((early_registered=0 AND state NOT IN ('usb_preparing','retired_local','skipped')) OR (early_registered=1 AND state='uploaded')) UNION ALL SELECT delivery_next FROM jobs WHERE scope=? AND uri LIKE 'lensdrop-usb://capture/%' AND state='uploaded' AND early_registered=2 AND delivery_id IS NOT NULL AND delivery_synced=0)";
        long due=Long.MAX_VALUE;try(Cursor c=engine.queue.getReadableDatabase().rawQuery(sql,new String[]{scope,scope,scope})){if(c.moveToFirst()&&!c.isNull(0))due=c.getLong(0);}if(new WatchLedger(engine.queue).usbToSync(scope).length()>0)due=0;return due;
    }catch(Exception e){return 0;}}
}
