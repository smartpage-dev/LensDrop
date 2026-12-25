package app.lensdrop.transfer.usb;
public final class Preview491Test {
 static int n;static void ok(boolean b){if(!b)throw new AssertionError();n++;}
 public static void main(String[] args){long a=PreviewIdentity491.token("event1","capture1"),b=PreviewIdentity491.token("event1","capture2");ok(a>0&&a<=(1L<<53)-1&&a!=b);ok(a==PreviewIdentity491.token("event1","capture1"));ok(a!=PreviewIdentity491.token("event2","capture1"));PreviewIdentity491 p=new PreviewIdentity491();ok(p.first(a));ok(!p.first(a));for(int i=0;i<513;i++)p.first(i+100);ok(p.first(a));
 for(int bits=0;bits<8;bits++)for(int attempt=1;attempt<=3;attempt++)for(long age:new long[]{-1,0,499,500,1999,2000,30000,30001}){boolean s=(bits&1)!=0,e=(bits&2)!=0,m=(bits&4)!=0;ok(AcquisitionOptions.reusePreflight(s,e,attempt,m,age)==(s&&e&&m&&attempt==1&&age>=0&&age<=30000));}
 ok(BurstSchedule.remainingDelay(2000,1000,2100)==900);ok(BurstSchedule.remainingDelay(2000,1000,3100)==0);ok(AcquisitionOptions.delay(false,1)==2000);ok(AcquisitionOptions.delay(true,2)==2000);
 System.out.println("PASS Beta491 opaque preview identity and conservative S9 preflight: "+n+" assertions");}
}
