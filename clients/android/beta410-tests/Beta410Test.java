package app.lensdrop.transfer.usb;
/** Host logic only: no Android lifecycle or hardware simulation claim. */
public final class Beta410Test {
 private static int n;
 private static void ok(boolean v,String m){if(!v)throw new AssertionError(m);n++;}
 public static void main(String[] args){
  for(long elapsed=0;elapsed<7000;elapsed++)for(boolean thumbnails:new boolean[]{false,true})for(boolean saved:new boolean[]{false,true}){
   long limit=thumbnails?(saved?150:2000):6000;
   ok(UsbPreviewPolicy.refreshDelay(10000+elapsed,10000,thumbnails,saved)==Math.max(0,limit-elapsed),"delay");
   ok(UsbPreviewPolicy.refreshDue(10000+elapsed,10000,thumbnails,saved)==(elapsed>=limit),"due");
  }
  ok(UsbPreviewPolicy.refreshDelay(99,100,true,true)==150,"clock rollback");
  ok(UsbPreviewPolicy.offset(0,-1)==0,"newer at first stays first");ok(UsbPreviewPolicy.offset(3,-1)==2,"newer moves one");ok(UsbPreviewPolicy.offset(3,1)==4,"older moves one");ok(UsbPreviewPolicy.offset(Integer.MAX_VALUE,1)==Integer.MAX_VALUE,"bounded offset");
  for(int i=-10;i<10;i++)ok(UsbPreviewPolicy.clampChoice(i,3)==(i>=0&&i<3?i:0),"settings range");
  System.out.println("PASS Beta410 policy: "+n+" assertions (exhaustive delay truth table; not Android UI)");
 }
}
