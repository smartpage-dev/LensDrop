package app.lensdrop.transfer.usb;
public final class UsbPreviewPolicyTest {
    private static int n;
    private static void ok(boolean value,String name){if(!value)throw new AssertionError(name);n++;System.out.println("PASS "+name);}
    public static void main(String[] args){
        ok(!UsbPreviewPolicy.refreshDue(999,0,true,true),"commit refresh coalesced");
        ok(UsbPreviewPolicy.refreshDue(1000,0,true,true),"commit refresh independent of camera backlog");
        ok(!UsbPreviewPolicy.refreshDue(1999,0,true,false),"poll rate bounded");
        ok(UsbPreviewPolicy.refreshDue(2000,0,true,false),"poll refresh independent of upload ownership");
        ok(!UsbPreviewPolicy.refreshDue(5999,0,false,true),"warm preview cadence");
        ok(UsbPreviewPolicy.refreshDue(6000,0,false,false),"warm metadata remains visible");
        ok(!UsbPreviewPolicy.refreshDue(99,100,true,true),"monotonic rollback guarded");
        ok(!UsbPreviewPolicy.decodeAllowed(true,128L*1024*1024),"system low memory blocks decode");
        ok(!UsbPreviewPolicy.decodeAllowed(false,32L*1024*1024-1),"heap guard");
        ok(UsbPreviewPolicy.decodeAllowed(false,32L*1024*1024),"adequate heap allows local decode");
        ok(UsbPreviewPolicy.MAX_PENDING==3&&UsbPreviewPolicy.REFILL_MS>=250&&UsbPreviewPolicy.RETRY_MS>=3000,"bounded preview queue and retry");
        System.out.println("PASS "+n+" local preview policy assertions");
    }
}
