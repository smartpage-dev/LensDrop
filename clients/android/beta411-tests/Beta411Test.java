package app.lensdrop.transfer.usb;
import app.lensdrop.transfer.PrintProfilePolicy;
public class Beta411Test {
 static int n; static void check(boolean b){n++;if(!b)throw new AssertionError("case "+n);}static void bad(Runnable r){boolean rejected=false;try{r.run();}catch(IllegalArgumentException e){rejected=true;}check(rejected);}
 public static void main(String[] a){
  for(long age:new long[]{-1,0,1,2499,2500,2501,120000})check(GroupSwitch411.quiet(10000,10000+age)==(age>=2500));
  check(!GroupSwitch411.quiet(-1,3000));
  GroupSwitch411.Request next=new GroupSwitch411.Request(null,1000),resume=new GroupSwitch411.Request("A",2000);
  check(next.target==null);check(resume.target.equals("A"));check(!next.expired(120999));check(next.expired(121000));check(next.expired(999));check(!resume.expired(2000));
  String[] pairs={"cp9550-strip-pair-auto","cp9550-strip-pair-manual","cp9550-strip-pair-type1","cp9550-strip-pair-type2"};
  for(String p:pairs){check(PrintProfilePolicy.isCp9550(p));check(PrintProfilePolicy.isDuplicatePair(p));check(!PrintProfilePolicy.isPrecomposedPair(p));for(int i=1;i<=5;i++)check(PrintProfilePolicy.pieces(p,i)==2*i);check(PrintProfilePolicy.plan(p,600,1800,400,600).length==2);check(PrintProfilePolicy.plan(p,600,1800,600,400)[0][4]==1);bad(()->PrintProfilePolicy.validateSource(p,1200,1800));}
  for(String p:new String[]{"cp9550-sheet-pair-type1","cp9550-sheet-pair-type2"}){check(PrintProfilePolicy.isCp9550(p));check(PrintProfilePolicy.isPrecomposedPair(p));check(!PrintProfilePolicy.isDuplicatePair(p));for(int i=1;i<=5;i++)check(PrintProfilePolicy.pieces(p,i)==2*i);double[][] x=PrintProfilePolicy.plan(p,1200,1800,400,600);check(x.length==1&&x[0][2]==400&&x[0][3]==600);check(PrintProfilePolicy.plan(p,1800,1200,400,600)[0][4]==1);bad(()->PrintProfilePolicy.validateSource(p,600,1800));check(PrintProfilePolicy.copyLabel(p,2).contains("4 intended strips"));}
  for(String p:new String[]{"cp9550-photo-4x6","cp9550-photo-6x8","cp9550-photo-6x85","cp9550-photo-6x9"}){check(PrintProfilePolicy.isCp9550(p));check(!PrintProfilePolicy.isPair(p));check(PrintProfilePolicy.pieces(p,3)==3);check(PrintProfilePolicy.plan(p,1800,1200,600,800).length==1);}
  check(!PrintProfilePolicy.isCp9550("unknown"));check(PrintProfilePolicy.copyLabel("cp9550-strip-pair-manual",1).contains("manual cut"));
  System.out.println("PASS "+n+" group timing and RC3 geometry/quantity assertions (host JVM; no camera/printer)");
 }
}
