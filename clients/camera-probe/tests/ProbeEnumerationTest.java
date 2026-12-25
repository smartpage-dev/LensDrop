package app.lensdrop.cameraprobe;
import java.io.*;import java.util.*;
public final class ProbeEnumerationTest {
 static int checks;static void ok(boolean b){if(!b)throw new AssertionError("check "+(checks+1));checks++;}
 static ProbeEnumeration.Item item(int h,int format){return new ProbeEnumeration.Item(h,0x10001,format,8,format==0x3801?"test.JPG":"folder",""," ");}
 public static void main(String[]args)throws Exception{
 StringBuilder log=new StringBuilder();final int[] calls={0},infos={0};ProbeEnumeration e=new ProbeEnumeration(new ProbeEnumeration.Reader(){public int[] handles(int s,int f,int p){calls[0]++;if(f==0x3801)return null;if(p==0)return new int[]{1,2};if(p==-1)return new int[]{1};if(p==1)return new int[]{1,2,3};return new int[0];}public ProbeEnumeration.Item info(int h){infos[0]++;return item(h,h==1?0x3001:0x3801);}public void check(){}},log);List<ProbeEnumeration.Item> r=e.scan(new int[]{0x10001});ok(r.size()==2&&infos[0]==3&&calls[0]==4);ok(log.toString().contains("FAILED (not an empty result)"));ok(log.toString().contains("0x00010001"));
 StringBuilder bound=new StringBuilder();int[] many=new int[1000];for(int i=0;i<many.length;i++)many[i]=i+1;ProbeEnumeration huge=new ProbeEnumeration(new ProbeEnumeration.Reader(){public int[] handles(int s,int f,int p){return many;}public ProbeEnumeration.Item info(int h){return item(h,0x3801);}public void check(){}},bound);ok(huge.scan(new int[]{1}).size()==200&&bound.toString().contains("bounded subset"));
 StringBuilder empty=new StringBuilder();ProbeEnumeration none=new ProbeEnumeration(new ProbeEnumeration.Reader(){public int[] handles(int s,int f,int p){return new int[0];}public ProbeEnumeration.Item info(int h){throw new AssertionError();}public void check(){}},empty);ok(none.scan(new int[]{1}).isEmpty()&&empty.toString().contains("0 handles")&&!empty.toString().contains("FAILED"));
 StringBuilder missing=new StringBuilder();ok(none.scan(null).isEmpty());
 System.out.println("PASS enumeration fallback, folder recursion/cycle, dedupe, cap, empty/failure: "+checks+" assertions");
 }
}
