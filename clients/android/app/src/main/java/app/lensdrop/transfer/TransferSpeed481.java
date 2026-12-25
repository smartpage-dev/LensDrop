package app.lensdrop.transfer;
import java.util.ArrayDeque;
/** In-process rolling rate of successful USB HTTP chunks. No network action or persistent data. */
final class TransferSpeed481 {
    private static String scope="";private static final ArrayDeque<long[]> samples=new ArrayDeque<>();
    static synchronized void sample(String s,long n,long elapsed){long now=android.os.SystemClock.elapsedRealtime();if(!scope.equals(s)){scope=s;samples.clear();}prune(now);if(samples.size()>=8)samples.removeFirst();if(n>0)samples.addLast(new long[]{n,Math.max(1,elapsed),now});}
    private static void prune(long now){while(!samples.isEmpty()&&(now<samples.peekFirst()[2]||now-samples.peekFirst()[2]>30000))samples.removeFirst();}
    static synchronized String label(String s){return label(s,0);}
    static synchronized String label(String s,long remaining){prune(android.os.SystemClock.elapsedRealtime());if(!scope.equals(s)||samples.isEmpty())return "";long b=0,ms=0;for(long[] a:samples){b+=a[0];ms+=a[1];}double rate=b*1000.0/ms;String text=String.format(java.util.Locale.ROOT,"Recent USB %.2f Mbps",rate*8/1e6);if(remaining>0&&samples.size()>=2){double seconds=remaining/rate;text+=" · ~"+(long)Math.ceil(seconds)+"s active transfer for known USB bytes (excludes waiting)";}return text;}
    private TransferSpeed481(){}
}
