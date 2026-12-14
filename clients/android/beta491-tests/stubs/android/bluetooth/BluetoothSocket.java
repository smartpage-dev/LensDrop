package android.bluetooth;
import java.io.*;
public class BluetoothSocket {
 public volatile boolean closed;public boolean connected,failConnect,failWrite,blockConnect;public int connects,writes;public final ByteArrayOutputStream received=new ByteArrayOutputStream();
 public void connect()throws IOException{connects++;if(blockConnect){long until=System.nanoTime()+15_000_000_000L;while(!closed&&System.nanoTime()<until)try{Thread.sleep(10);}catch(InterruptedException e){throw new IOException(e);}throw new IOException("fixture blocked");}if(failConnect)throw new IOException("fixture");connected=true;}
 public boolean isConnected(){return connected&&!closed;}
 public OutputStream getOutputStream(){return new OutputStream(){public void write(int b)throws IOException{writes++;if(failWrite)throw new IOException("uncertain fixture");received.write(b);}public void write(byte[] b,int o,int n)throws IOException{writes++;if(failWrite){received.write(b,o,Math.min(1,n));throw new IOException("uncertain fixture");}received.write(b,o,n);}};}
 public void close()throws IOException{closed=true;connected=false;}
}
