package app.lensdrop.transfer;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class RecoveryJob extends JobService {
    private static final int ID=42;
    private static final class Run {volatile boolean stopped;volatile UploadEngine engine;final ExecutorService executor=Executors.newSingleThreadExecutor();}
    private Run run;
    static void schedule(Context context){
        JobInfo info=new JobInfo.Builder(ID,new ComponentName(context,RecoveryJob.class))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).setPeriodic(15*60*1000L).build();
        int result=context.getSystemService(JobScheduler.class).schedule(info);
        if(result==JobScheduler.RESULT_FAILURE)new Config(context).status("Periodic recovery unavailable; reopen app to resume.");
    }
    static void cancel(Context context){context.getSystemService(JobScheduler.class).cancel(ID);}
    @Override public boolean onStartJob(JobParameters parameters){
        if(EventService.RUNNING.get()||!UsbTransferControl.any(new Config(this)))return false;
        if(run!=null)return false;Run r=new Run();run=r;
        r.executor.execute(()->{
            try{
                r.engine=new UploadEngine(this);SavedTransferCoordinator saved=new SavedTransferCoordinator(this,r.engine,()->!r.stopped&&!EventService.RUNNING.get());long deadline=android.os.SystemClock.elapsedRealtime()+60000;
                while(!r.stopped&&!EventService.RUNNING.get()&&android.os.SystemClock.elapsedRealtime()<deadline){if(!saved.current())break;saved.tick();if(!r.stopped&&!EventService.RUNNING.get()&&r.engine.config.active()&&!app.lensdrop.transfer.usb.UsbDeskActivity.cameraHasPriority())r.engine.tick();Thread.sleep(1000);}
            }catch(Exception ignored){}finally{
                if(r.engine!=null)r.engine.close();new android.os.Handler(android.os.Looper.getMainLooper()).post(()->{if(run==r){run=null;if(!r.stopped)jobFinished(parameters,false);}});r.executor.shutdown();
            }
        });return true;
    }
    @Override public boolean onStopJob(JobParameters parameters){Run r=run;if(r!=null){run=null;r.stopped=true;if(r.engine!=null)r.engine.stopped=true;}return UsbTransferControl.any(new Config(this));}
}
