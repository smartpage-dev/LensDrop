package app.lensdrop.transfer.usb;
import java.io.IOException;
/** Worker-confined rate limit; cheap cancellation always runs. */
final class GuardThrottle {
    private long next=Long.MIN_VALUE;
    void reset(){next=Long.MIN_VALUE;}
    void check(long now,JpegStructure.Check fast,JpegStructure.Check full)throws IOException{
        fast.check();if(now>=next){next=now+250;full.check();}
    }
}
