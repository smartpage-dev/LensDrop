package app.lensdrop.transfer.usb;
import java.util.*;
/** Session-local seen set. PTP handles are opaque, not ordered. */
final class EventGate {
    private final Set<Integer> seen=new HashSet<>();private boolean armed;
    void drain(){armed=false;}void arm(){armed=true;}
    boolean record(PtpWire.Event e){boolean fresh=e.objectAdded()&&e.params.length>0&&e.params[0]!=0&&e.params[0]!=-1&&seen.size()<4096&&seen.add(e.params[0]);return armed&&fresh;}
    boolean full(){return seen.size()>=4096;}
}
