package app.lensdrop.cameraprobe;
import java.io.*;import java.nio.file.*;import java.util.*;
/** Executes the updated CopyVerifier and JpegStructure on synthetic fixtures. */
public final class AuditFixtureTest {
  public static void main(String[] a)throws Exception{
    Map<String,JpegStructure.Verdict> expect=new LinkedHashMap<>();
    expect.put("complete_baseline_exif.jpg",JpegStructure.Verdict.COMPLETE);expect.put("complete_progressive_exif.jpg",JpegStructure.Verdict.COMPLETE);
    expect.put("complete_restart_markers.jpg",JpegStructure.Verdict.COMPLETE);expect.put("fill_ff_before_marker.jpg",JpegStructure.Verdict.COMPLETE);
    expect.put("corrupt_exif_thumbnail_dqt.jpg",JpegStructure.Verdict.COMPLETE);expect.put("padded_zero_to_512.jpg",JpegStructure.Verdict.COMPLETE_TRAILING_ZERO);
    expect.put("padded_ff_to_512.jpg",JpegStructure.Verdict.COMPLETE_TRAILING_FF);expect.put("progressive_zero_padded.jpg",JpegStructure.Verdict.COMPLETE_TRAILING_ZERO);
    expect.put("small_zero_padded_to_557568.jpg",JpegStructure.Verdict.COMPLETE_TRAILING_ZERO);expect.put("trailing_undeclared_jpeg.jpg",JpegStructure.Verdict.COMPLETE_TRAILING_JPEG);
    expect.put("truncated_in_scan_at_557568.jpg",JpegStructure.Verdict.TRUNCATED);expect.put("truncated_after_exif_thumb.jpg",JpegStructure.Verdict.TRUNCATED);
    expect.put("malformed_primary_dqt_length.jpg",JpegStructure.Verdict.MALFORMED);
    int fails=0;File dir=new File(a[0]);
    for(Map.Entry<String,JpegStructure.Verdict> e:expect.entrySet()){File f=new File(dir,e.getKey());String cv;
      try{cv="ACCEPT sha256="+CopyVerifier.hash(f,f.length()).substring(0,12);}catch(IOException x){cv="REJECT "+x.getMessage();}
      long t0=System.nanoTime();JpegStructure.Report r=JpegStructure.scan(f);long ms=(System.nanoTime()-t0)/1_000_000;
      boolean ok=r.verdict==e.getValue() && (cv.startsWith("ACCEPT")== (e.getValue()==JpegStructure.Verdict.COMPLETE));if(!ok)fails++;
      System.out.printf(Locale.ROOT,"%-34s gate: %-36s structure: %s [%d ms]%s%n",e.getKey(),cv,r,ms,ok?"":"  <-- UNEXPECTED (wanted "+e.getValue()+")");}
    if(fails>0)throw new AssertionError(fails+" fixture verdicts differ");
    System.out.println("AUDIT fixture verdicts: "+expect.size()+"/"+expect.size()+" as expected");
  }
}
