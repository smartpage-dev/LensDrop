package app.lensdrop.transfer.usb;
import java.util.*;
public final class UsbDiagnosticTraceTest {
    static int checks;
    static void ok(boolean v,String m){if(!v)throw new AssertionError(m);checks++;}
    public static void main(String[] args)throws Exception{
        UsbDiagnosticTrace t=new UsbDiagnosticTrace();ok(t.takeDirty()==null,"empty is clean");
        for(int i=0;i<1140;i++)t.add(i,UsbDiagnosticTrace.Kind.CAMERA_SAVED,i*2,i%7);
        ok(t.entries().size()==1024,"bounded ring");ok(t.dropped()==116,"eviction count");ok(t.entries().get(0).time==116,"oldest evicted");ok(t.entries().get(1023).a==2278,"latest retained");
        String value=t.takeDirty();ok(value!=null&&value.length()<UsbDiagnosticTrace.MAX_TEXT,"bounded persistence");ok(t.takeDirty()==null,"no redundant flush");
        UsbDiagnosticTrace copy=UsbDiagnosticTrace.decode(value);ok(copy.encode().equals(value),"restart roundtrip");ok(copy.takeDirty()==null,"restart clean");
        ok(UsbDiagnosticTrace.decode("1\t0\n1\tsecret_token\t0\t0\n").entries().isEmpty(),"unknown kind rejected");ok(UsbDiagnosticTrace.decode("1\t0\n1\tCAMERA_SAVED\tprivate.jpg\t0\n").entries().isEmpty(),"raw string rejected");ok(UsbDiagnosticTrace.decode("x".repeat(UsbDiagnosticTrace.MAX_TEXT+1)).entries().isEmpty(),"oversize rejected");
        ok(UsbDiagnosticTrace.error("https://private.example/token") == UsbDiagnosticTrace.Error.SERVER_OTHER,"unknown server detail not exported");ok(UsbDiagnosticTrace.error("waiting_for_validated_internet")==UsbDiagnosticTrace.Error.VALIDATED_INTERNET,"offline category");ok(UsbDiagnosticTrace.error("http_429")==UsbDiagnosticTrace.Error.RATE_LIMIT,"rate limit category");
        // Exhaustively compare the diagnostic explanation to the actual unmodified scheduler.
        for(int mask=0;mask<4096;mask++)for(int pending:new int[]{0,1,6})for(long now:new long[]{900,1999,2000,5000}){
            boolean[] v=new boolean[12];for(int i=0;i<12;i++)v[i]=(mask&(1<<i))!=0;
            boolean real=UsbLiveWork.allowed(v[0],v[1],v[2],v[3],v[4],v[5],v[6],v[7],v[8],pending,v[9],v[10],1000,now);
            boolean canUpload=v[11],paused=(mask&2)!=0;
            UsbDiagnosticTrace.Kind reason=UsbDiagnosticTrace.gate(v[0],v[1],v[2],v[3],v[4],v[5],v[6],v[7],v[8],pending,v[9],v[10],1000,now,paused,canUpload);
            ok((reason==UsbDiagnosticTrace.Kind.GATE_OPEN)==(real&&(!paused||canUpload)),"gate parity");
        }
        Thread a=new Thread(()->{for(int i=0;i<1000;i++)copy.add(i,UsbDiagnosticTrace.Kind.OUTPUT_READY,i,0);}),b=new Thread(()->{for(int i=0;i<1000;i++)copy.add(i,UsbDiagnosticTrace.Kind.UPLOAD_RECEIPT,i,0);});a.start();b.start();a.join();b.join();ok(copy.entries().size()==1024&&copy.dropped()==2116,"concurrent bounded writes");ok(UsbDiagnosticTrace.decode(copy.encode()).encode().equals(copy.encode()),"concurrent snapshot valid");
        System.out.println("PASS USB diagnostic trace: "+checks+" assertions (including 49,152 gate parity combinations)");
    }
}
