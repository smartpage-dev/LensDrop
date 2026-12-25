package app.lensdrop.transfer.usb;

import java.io.IOException;
import java.util.List;

/** Choose one job only, from durable state. Camera and resource gates belong to the caller. */
final class UsbMediaSchedule {
    static final long FOLLOW_UP_MS=120, LARGE_QUEUE_FOLLOW_UP_MS=400;
    enum Action { UPLOAD, PREPARE }
    static final class Work {
        final BetaCaptureStore.Capture capture; final Action action; final int priority;
        Work(BetaCaptureStore.Capture c,Action a,int rank){capture=c;action=a;priority=rank;}
    }
    private UsbMediaSchedule(){}
    static Work next(BetaCaptureStore st,BetaUploadStore out,List<BetaCaptureStore.Capture> rows,
                     boolean uploads,boolean preparation,long now,JpegStructure.Check guard)throws IOException {
        Work best=null;
        for(BetaCaptureStore.Capture c:rows){
            guard.check();
            boolean due=uploads&&out.due(out.read(c),now);
            Work candidate=null;
            if(due&&out.outputReady(c)) candidate=new Work(c,Action.UPLOAD,c.autoUpload?2:0);
            else if(preparation&&st.state(c).equals("OUTPUT_PENDING"))
                candidate=new Work(c,Action.PREPARE,due?(c.autoUpload?3:1):4);
            if(candidate!=null&&(best==null||candidate.priority<best.priority))best=candidate;
            if(best!=null&&best.priority==0)break;
        }
        return best;
    }
    static long followUp(boolean completed,int records){return !completed?-1:records>300?LARGE_QUEUE_FOLLOW_UP_MS:FOLLOW_UP_MS;}
    static long estimateSeconds(int pending,long recentProcessingMs){
        if(pending<=0||recentProcessingMs<=0)return -1;
        return Math.max(1,(pending*Math.min(recentProcessingMs,120000L)+999)/1000);
    }
}
