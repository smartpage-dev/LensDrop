package app.lensdrop.cameraprobe;
import java.io.*;
import java.nio.*;
import java.util.*;
import java.util.concurrent.TimeoutException;

/** Fake request driver, not a claim about native Android cancellation behavior. */
public final class InterruptPumpTest {
 static int n;static void ok(boolean v){if(!v)throw new AssertionError("interrupt check "+(n+1));n++;}
 interface Task{void run()throws Exception;}static void fails(Task t)throws Exception{try{t.run();throw new AssertionError("expected IO refusal");}catch(IOException e){n++;}}
 static byte[] event(int handle){return ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN).putInt(16).putShort((short)4).putShort((short)0xc108).putInt(-1).putInt(handle).array();}
 static final class Driver implements InterruptPump.Link{
  final ArrayDeque<Object> outcomes=new ArrayDeque<>();boolean outstanding,closed;int queued,cancelled;boolean refuse,failCancel;
  public boolean queue(){ok(!outstanding&&!closed);queued++;if(refuse)return false;outstanding=true;return true;}
  public byte[] await(int timeout)throws IOException,TimeoutException{ok(outstanding);Object x=outcomes.remove();if(x instanceof TimeoutException)throw (TimeoutException)x;if(x instanceof IOException)throw (IOException)x;outstanding=false;return (byte[])x;}
  public void cancel()throws IOException{ok(outstanding);cancelled++;if(failCancel)throw new IOException("cancel failed");}
  public void close(){closed=true;}
 }
 public static void main(String[] args)throws Exception{
  Driver d=new Driver();d.outcomes.add(new TimeoutException());d.outcomes.add(event(101));d.outcomes.add(new TimeoutException());d.outcomes.add(new byte[0]);d.outcomes.add(event(102));
  try(InterruptPump p=new InterruptPump(d)){
   ok(p.quiescent());ok(p.poll(80)==null&&!p.quiescent());ok(d.queued==1);ok(p.quiesce().params[0]==101&&p.quiescent());ok(d.cancelled==1);ok(p.poll(80)==null);ok(p.quiesce()==null&&p.quiescent());ok(p.poll(250).params[0]==102&&p.quiescent());ok(d.queued==3);
  }ok(d.closed);
  Driver timed=new Driver();timed.outcomes.add(new TimeoutException());timed.outcomes.add(new TimeoutException());InterruptPump t=new InterruptPump(timed);ok(t.poll(80)==null);fails(t::quiesce);ok(t.uncertain()&&!t.quiescent());fails(()->t.poll(80));fails(t::close);ok(timed.closed);
  Driver wrong=new Driver();wrong.outcomes.add(new IOException("unexpected completion"));InterruptPump w=new InterruptPump(wrong);fails(()->w.poll(80));ok(w.uncertain()&&!w.quiescent());fails(w::close);ok(wrong.closed);
  Driver cancelled=new Driver();cancelled.outcomes.add(new TimeoutException());cancelled.failCancel=true;InterruptPump c=new InterruptPump(cancelled);ok(c.poll(80)==null);fails(c::quiesce);ok(c.uncertain());fails(c::close);ok(cancelled.closed);
  Driver raced=new Driver();raced.outcomes.add(new TimeoutException());raced.outcomes.add(event(103));InterruptPump r=new InterruptPump(raced);ok(r.poll(80)==null);fails(r::close);ok(raced.closed&&!r.uncertain());
  Driver invalid=new Driver();invalid.outcomes.add(new byte[]{1,2,3});try(InterruptPump i=new InterruptPump(invalid)){fails(()->i.poll(80));ok(i.quiescent()&&!i.uncertain());}
  Driver denied=new Driver();denied.refuse=true;try(InterruptPump p=new InterruptPump(denied)){fails(()->p.poll(80));ok(p.quiescent()&&!p.uncertain());}
  System.out.println("PASS simulated interrupt completion, timeout, cancellation race and fail-closed ownership: "+n+" assertions");
 }
}
