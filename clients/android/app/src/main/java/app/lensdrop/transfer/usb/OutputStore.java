package app.lensdrop.transfer.usb;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;

/** Separate, immutable derivative objects; original candidate path is never written here. */
final class OutputStore {
    static final long CAP=512L*1024*1024;static final int MAX_FILES=2000;
    static final String HEADER="source_sha256\tsource_bytes\tprofile\twidth\theight\tquality_used\toutput_bytes\toutput_sha256\ttarget_met\tmode";
    static final class Result{
        final String source,profile,hash,mode;final long sourceBytes,bytes;final int width,height,quality;final boolean targetMet;final File file;
        Result(String source,long sb,String profile,int w,int h,int q,long b,String hash,boolean target,String mode,File f){this.source=source;sourceBytes=sb;this.profile=profile;width=w;height=h;quality=q;bytes=b;this.hash=hash;targetMet=target;this.mode=mode;file=f;}
        String row(){return String.join("\t",source,Long.toString(sourceBytes),profile,Integer.toString(width),Integer.toString(height),Integer.toString(quality),Long.toString(bytes),hash,Boolean.toString(targetMet),mode);}
        String name(){return source+"-"+profile+".jpg";}
    }
    static String sourceId(File source)throws IOException{String name=source.getName();if(!name.matches("[a-f0-9]{64}\\.jpg")||!source.isFile()||Files.isSymbolicLink(source.toPath()))throw new IOException("Invalid original candidate");return name.substring(0,64);}
    private final File root;
    OutputStore(File root)throws IOException{this.root=root;if(!root.isDirectory()&&!root.mkdirs()&&!root.isDirectory())throw new IOException("Output folder unavailable");if(Files.isSymbolicLink(root.toPath()))throw new IOException("Unsafe output directory");}
    private File entry(String source,OutputProfile p){return new File(root,source+"-"+p.key());}
    static void checkSource(File f)throws IOException{if(!CopyVerifier.rawHash(f,f.length()).equals(sourceId(f)))throw new IOException("Original SHA mismatch");}
    // No automatic deletion of committed derivatives. Temp folders from interrupted jobs are cleaned only by explicit retry.
    long used()throws IOException{long n=0;int count=0;File[] fs=root.listFiles();if(fs==null)throw new IOException("Output folder unreadable");for(File f:fs){if(Files.isSymbolicLink(f.toPath())||!f.isDirectory())throw new IOException("Unexpected output entry");File[] inner=f.listFiles();if(inner==null)throw new IOException("Output entry unreadable");for(File x:inner){if(!x.isFile()||Files.isSymbolicLink(x.toPath()))throw new IOException("Unexpected output file");n+=x.length();}count++;}if(n>CAP||count>MAX_FILES)throw new IOException("Output cap reached; originals retained");return n;}
    private void cleanPartial(File d)throws IOException{if(!d.exists())return;if(!d.isDirectory()||Files.isSymbolicLink(d.toPath()))throw new IOException("Unsafe partial output");File[] fs=d.listFiles();if(fs==null)throw new IOException("Partial unreadable");for(File f:fs){if(!f.getName().matches("image\\.jpg|result\\.tsv")||!f.isFile()||Files.isSymbolicLink(f.toPath()))throw new IOException("Unexpected partial output file");Files.delete(f.toPath());}Files.delete(d.toPath());}
    Result existing(File source,OutputProfile p,JpegStructure.Check guard)throws IOException{String id=sourceId(source);if(p.original())return null;File dir=entry(id,p);if(!dir.exists())return null;return read(dir,id,source.length(),p,guard);}
    private Result read(File dir,String sourceId,long sourceBytes,OutputProfile p,JpegStructure.Check guard)throws IOException{
        guard.check();if(!dir.isDirectory()||Files.isSymbolicLink(dir.toPath()))throw new IOException("Invalid output entry");File meta=new File(dir,"result.tsv"),f=new File(dir,"image.jpg");if(!meta.isFile()||meta.length()>2048||Files.isSymbolicLink(meta.toPath())||!f.isFile()||Files.isSymbolicLink(f.toPath()))throw new IOException("Incomplete derivative; no fallback to original");
        List<String> lines=Files.readAllLines(meta.toPath(),StandardCharsets.UTF_8);if(lines.size()!=2||!HEADER.equals(lines.get(0)))throw new IOException("Invalid derivative metadata");String[] v=lines.get(1).split("\t",-1);if(v.length!=10)throw new IOException("Invalid derivative record");
        try{Result r=new Result(v[0],Long.parseLong(v[1]),v[2],Integer.parseInt(v[3]),Integer.parseInt(v[4]),Integer.parseInt(v[5]),Long.parseLong(v[6]),v[7],Boolean.parseBoolean(v[8]),v[9],f);if(!r.source.equals(sourceId)||r.sourceBytes!=sourceBytes||!r.profile.equals(p.key())||!r.hash.matches("[a-f0-9]{64}")||!"derived".equals(r.mode)||!Arrays.stream(p.attempts()).anyMatch(q->q==r.quality)||!v[8].equals(Boolean.toString(p.meets(r.bytes)))||r.targetMet!=p.meets(r.bytes))throw new IOException("Derivative identity mismatch");JpegStructure.Report s=JpegStructure.scan(f,guard);if(s.verdict!=JpegStructure.Verdict.COMPLETE||s.width!=r.width||s.height!=r.height||s.orientation>1||s.exif||s.mpf||!CopyVerifier.rawHash(f,r.bytes).equals(r.hash))throw new IOException("Derivative validation failed");return r;}catch(NumberFormatException e){throw new IOException("Invalid derivative record",e);}
    }
    // Read a committed derivative without requiring the temporary original to still exist.
    Result stored(String id,long sourceBytes,OutputProfile p,int sourceWidth,int sourceHeight,int orientation,JpegStructure.Check guard)throws IOException{
        if(!id.matches("[a-f0-9]{64}")||sourceBytes<4||sourceBytes>CopyVerifier.LIMIT||p.original())throw new IOException("Invalid saved derivative identity");
        File dir=entry(id,p);if(!dir.exists())return null;
        Result r=read(dir,id,sourceBytes,p,guard);int[] d=p.dimensions(sourceWidth,sourceHeight,orientation);
        if(r.width!=d[0]||r.height!=d[1])throw new IOException("Stored derivative geometry mismatch");return r;
    }
    boolean mayBeStored(String id,OutputProfile p){return new File(entry(id,p),"result.tsv").isFile();}
    interface Encoder {int encode(File destination,OutputProfile p,int w,int h,JpegStructure.Check guard)throws IOException;}
    Result create(File source,OutputProfile p,Encoder encoder,JpegStructure.Check guard)throws IOException{
        guard.check();checkSource(source);JpegStructure.Report original=JpegStructure.scan(source,guard);if(!original.accepted())throw new IOException("Source JPEG not accepted");int[] d=p.dimensions(original.width,original.height,original.orientation);String id=sourceId(source);
        if(p.original())return new Result(id,source.length(),p.key(),d[0],d[1],100,source.length(),id,true,"original",source);
        Result prior=existing(source,p,guard);if(prior!=null){if(prior.width!=d[0]||prior.height!=d[1])throw new IOException("Stored geometry mismatch");return prior;}
        File dest=entry(id,p),temp=new File(root,"part-"+id+"-"+p.key());cleanPartial(temp);long used=used();File[] entries=root.listFiles();if(entries==null||entries.length>=MAX_FILES||used>=CAP)throw new IOException("Derivative storage cap reached; export existing files");CopyVerifier.checkSize(CopyVerifier.LIMIT,root.getUsableSpace());if(!temp.mkdir())throw new IOException("Cannot stage derivative");
        try{File out=new File(temp,"image.jpg");int q=encoder.encode(out,p,d[0],d[1],guard);guard.check();long n=out.length();if(n<4||n>CopyVerifier.LIMIT||n+2048>CAP-used||!Arrays.stream(p.attempts()).anyMatch(x->x==q))throw new IOException("Derivative size/quality outside policy");JpegStructure.Report s=JpegStructure.scan(out,guard);if(s.verdict!=JpegStructure.Verdict.COMPLETE||s.width!=d[0]||s.height!=d[1]||s.exif||s.mpf)throw new IOException("Derived JPEG structure or geometry invalid");String sha=CopyVerifier.rawHash(out,n);Result r=new Result(id,source.length(),p.key(),d[0],d[1],q,n,sha,p.meets(n),"derived",out);try(FileOutputStream meta=new FileOutputStream(new File(temp,"result.tsv"))){meta.write((HEADER+"\n"+r.row()+"\n").getBytes(StandardCharsets.UTF_8));meta.getFD().sync();}guard.check();checkSource(source);Files.move(temp.toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE);return read(dest,id,source.length(),p,guard);
        }finally{cleanPartial(temp);}
    }
    void clearDerived(JpegStructure.Check guard)throws IOException{
        File[] entries=root.listFiles();if(entries==null)throw new IOException("Output folder unreadable");for(File d:entries){guard.check();if(!d.getName().matches("(part-)?[a-f0-9]{64}-v1-(delivery|print)-e[0-9]+-q[0-9]+-k[0-9]+"))throw new IOException("Unexpected output path; nothing outside output store touched");cleanPartial(d);}
    }
    static void export(List<Result> results,OutputStream destination,JpegStructure.Check guard)throws IOException{
        export(results,destination,guard,null);
    }
    static void export(List<Result> results,OutputStream destination,JpegStructure.Check guard,String retentionLedger)throws IOException{
        if(results.isEmpty()||results.size()>CandidateArchive.MAX_FILES)throw new IOException("No output or count cap");Set<String> names=new HashSet<>();StringBuilder manifest=new StringBuilder(HEADER).append('\n');for(Result r:results){guard.check();if(!names.add(r.name())||!CopyVerifier.rawHash(r.file,r.bytes).equals(r.hash))throw new IOException("Output changed before export");}
        try(ZipOutputStream zip=new ZipOutputStream(destination)){zip.setLevel(0);byte[] b=new byte[65536];for(Result r:results){guard.check();zip.putNextEntry(new ZipEntry("outputs/"+r.name()));MessageDigest digest;try{digest=MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException e){throw new AssertionError(e);}long size=0;try(InputStream in=new FileInputStream(r.file)){int n;while((n=in.read(b))!=-1){guard.check();size+=n;if(size>r.bytes)throw new IOException("Output grew");digest.update(b,0,n);zip.write(b,0,n);}}StringBuilder h=new StringBuilder();for(byte x:digest.digest())h.append(String.format(Locale.ROOT,"%02x",x&255));if(size!=r.bytes||!h.toString().equals(r.hash))throw new IOException("Output changed during export");zip.closeEntry();manifest.append(r.row()).append('\n');}zip.putNextEntry(new ZipEntry("output-manifest.tsv"));zip.write(manifest.toString().getBytes(StandardCharsets.UTF_8));zip.closeEntry();if(retentionLedger!=null){zip.putNextEntry(new ZipEntry("retention-ledger.tsv"));zip.write(retentionLedger.getBytes(StandardCharsets.UTF_8));zip.closeEntry();}zip.finish();}
    }
}
