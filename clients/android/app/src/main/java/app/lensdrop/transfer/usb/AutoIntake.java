package app.lensdrop.transfer.usb;

import java.io.*;
import java.util.*;

/** Serial, bounded controller; only armed Panasonic C108 events may start automatic reads.
 * Source attempts are synchronous on the exclusive USB worker. A failed transfer never enters the gallery. */
final class AutoIntake {
    interface Source { Outcome attempt(int handle)throws IOException; default Outcome attempt(int handle,int number)throws IOException{return attempt(handle);} default void prepare(int handle)throws IOException{} default void observed(int handle)throws IOException{} default void terminal(int handle){} void retryWait()throws IOException; }
    interface Update { void changed(AutoIntake state,Outcome result); }
    enum State { NOT_READY,SAVED,DUPLICATE,REJECTED,SKIPPED }
    static final class Outcome {
        final State state;final File file;final String detail;final JpegStructure.Report structure;
        Outcome(State state,File file,String detail){this(state,file,detail,null);}
        Outcome(State state,File file,String detail,JpegStructure.Report structure){this.state=state;this.file=file;this.detail=detail;this.structure=structure;}
    }
    final AutoJournal journal;private final Source source;private final Update update;
    private final Set<Integer> handled=new HashSet<>();
    private static final class Pending {final int handle;final long observedAt;boolean prepared;Pending(int h,long t){handle=h;observedAt=t;}}
    private final ArrayDeque<Pending> queue=new ArrayDeque<>();
    int observed,saved,duplicates,rejected,skipped,preArm,duplicateEvents,pending,maxPending;boolean armed,processing;long savedMs,maxSavedMs,lastQueueWaitMs,lastProcessingMs;
    AutoIntake(AutoJournal journal,Source source,Update update){this.journal=journal;this.source=source;this.update=update;}
    void arm()throws IOException{journal.record("ARMED","-","Shoot only after ARMED; C108 only; no gap recovery by stale handle");armed=true;update.changed(this,null);}
    // Compatibility entry point for manual controller tests. Live code uses separate observe/process phases.
    void event(PtpWire.Event e,boolean sessionFresh)throws IOException{observe(e,sessionFresh);if(hasPending())processNext();}
    boolean hasPending(){return !queue.isEmpty();}
    void observe(PtpWire.Event e,boolean sessionFresh)throws IOException{
        if(!e.objectAdded()||e.params.length==0)return;int handle=e.params[0];if(handle==0||handle==-1)return;
        if(e.code!=0xc108){journal.record("OTHER_EVENT",handle,"Not auto-acquired: "+Integer.toHexString(e.code));return;}
        if(!armed){preArm++;journal.record("PRE_ARM",handle,"Excluded before ARMED");return;}
        if(!sessionFresh||handled.contains(handle)){duplicateEvents++;journal.record("DUP_EVENT",handle,"Already seen during this USB session; not re-read");return;}
        if(handled.size()>=AutoJournal.MAX_HANDLES)throw new IOException("Acquisition handle cap reached; stop and reconcile SD originals");
        long started=System.nanoTime();source.observed(handle);journal.record("PENDING",handle,"Fresh C108 observed");handled.add(handle);queue.addLast(new Pending(handle,started));observed++;pending++;maxPending=Math.max(maxPending,pending);update.changed(this,null);
    }
    // Bounded look-ahead. Source preflight is read-only; no PTP requests overlap.
    void prepareWindow(int limit)throws IOException{
        if(processing)throw new IOException("Cannot preflight during active transfer");
        int n=0;for(Pending entry:queue){if(n++>=limit)break;if(!entry.prepared){source.prepare(entry.handle);entry.prepared=true;}}
    }
    void processNext()throws IOException{
        Pending entry=queue.peekFirst();if(entry==null)return;
        if(processing)throw new IOException("Overlapping acquisition refused");processing=true;
        try{int handle=entry.handle;long started=entry.observedAt,processingAt=System.nanoTime();long queueMs=Math.max(0,(processingAt-started)/1_000_000);
        Outcome result=null;for(int i=1;i<=3;i++){journal.record("TRY",handle,"Attempt "+i);result=source.attempt(handle,i);if(result.state!=State.NOT_READY)break;if(i<3)source.retryWait();}
        if(result==null||result.state==State.NOT_READY)result=new Outcome(State.REJECTED,null,"ObjectInfo unavailable after 3 attempts; compare SD");
        if(result.state==State.SAVED||result.state==State.DUPLICATE){if(result.file==null||!result.file.isFile()||!result.file.getName().matches("[a-f0-9]{64}\\.jpg"))throw new IOException("Committed file identity unavailable; reconcile");journal.record(result.state.name(),handle,result.file.getName().substring(0,64)+" bytes="+result.file.length());if(result.state==State.SAVED){saved++;long ms=Math.max(0,(System.nanoTime()-started)/1_000_000);savedMs+=ms;maxSavedMs=Math.max(maxSavedMs,ms);}else duplicates++;}
        else{journal.record(result.state.name(),handle,result.detail);if(result.state==State.REJECTED)rejected++;else skipped++;}
        lastQueueWaitMs=queueMs;lastProcessingMs=Math.max(0,(System.nanoTime()-processingAt)/1_000_000);journal.record("METRIC",handle,"observedToTerminalMs="+Math.max(0,(System.nanoTime()-started)/1_000_000)+" queueWaitMs="+queueMs+" processingMs="+lastProcessingMs+" state="+result.state+(result.detail==null?"":" "+result.detail));
        queue.removeFirst();pending--;processing=false;update.changed(this,result);source.terminal(handle);
        }finally{processing=false;}
    }
    String summary(){return "New saved / 新相: "+saved+" · Pending / 處理中: "+pending+" · Failed / 失敗: "+rejected+" · Peak pending: "+maxPending+"\nFresh C108: "+observed+" · Duplicate bytes: "+duplicates+" · Duplicate events: "+duplicateEvents+" · Non-JPEG: "+skipped+" · Pre-arm excluded: "+preArm+(saved==0?"":"\nSaved latency avg "+(savedMs/saved)+"ms · max "+maxSavedMs+"ms (observed event → saved)");}
}
