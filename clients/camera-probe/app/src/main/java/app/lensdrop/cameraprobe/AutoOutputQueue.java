package app.lensdrop.cameraprobe;

import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Portable local processing contract. No Android, camera, event, publication or network API.
 * Immutable source-keyed jobs, original and derivative storage are disjoint. One processing worker.
 * Different source hashes remain different captures even when their derivative hashes are identical.
 */
final class AutoOutputQueue {
    static final int MAX_JOBS=1000;
    enum Mode { ORIGINAL, BOTH, OPTIMIZED }
    static final class Policy {
        final Mode mode;final OutputProfile delivery,print;
        Policy(Mode mode,OutputProfile delivery,OutputProfile print){
            this.mode=Objects.requireNonNull(mode);this.delivery=delivery;this.print=print;
            if(mode==Mode.ORIGINAL){if(delivery!=null||print!=null)throw new IllegalArgumentException("Original mode has no derived profile");}
            else if(delivery==null||delivery.original()||!delivery.purpose.equals("delivery")||(print!=null&&(print.original()||!print.purpose.equals("print"))))throw new IllegalArgumentException("Automatic output requires non-original profiles");
        }
        String key(){return mode.name()+" "+(delivery==null?"-":delivery.key())+" "+(print==null?"-":print.key());}
    }
    static final class Job {
        final String id;final long bytes,created;final int width,height,orientation;final Policy policy;
        Job(String id,long bytes,int w,int h,int o,long created,Policy policy)throws IOException{
            if(!id.matches("[a-f0-9]{64}")||bytes<4||bytes>CopyVerifier.LIMIT||w<1||h<1||(long)w*h>100_000_000||o<0||o>8||created<0||policy.mode==Mode.ORIGINAL)throw new IOException("Invalid automatic output job");
            this.id=id;this.bytes=bytes;this.width=w;this.height=h;this.orientation=o;this.created=created;this.policy=policy;
            policy.delivery.dimensions(w,h,o);if(policy.print!=null)policy.print.dimensions(w,h,o);
        }
        String row(){return String.join("\t","1",id,Long.toString(bytes),Integer.toString(width),Integer.toString(height),Integer.toString(orientation),Long.toString(created),policy.mode.name(),profile(policy.delivery),profile(policy.print));}
    }
    interface EncoderFactory { OutputStore.Encoder encoder(File source); }
    interface DirectorySync {void sync(File directory)throws IOException;}
    private static final Object REGISTER_LOCK=new Object();
    private final File jobs,originals;private final OutputStore outputs;private final DirectorySync directorySync;
    AutoOutputQueue(File base)throws IOException{
        this(base,AutoOutputQueue::hostDirectorySync);
    }
    AutoOutputQueue(File base,DirectorySync sync)throws IOException{
        this(new File(base,"probe-auto-jobs"),new File(base,"probe-jpegs"),new File(base,"probe-auto-outputs"),sync);
    }
    AutoOutputQueue(File jobs,File originals,File derivatives,DirectorySync sync)throws IOException{
        this.jobs=jobs;this.originals=originals;this.directorySync=Objects.requireNonNull(sync);ensureDir(jobs);if(originals.exists()&&(!originals.isDirectory()||Files.isSymbolicLink(originals.toPath())))throw new IOException("Unsafe original directory");outputs=new OutputStore(derivatives);
    }
    static void ensureDir(File f)throws IOException{if(!f.isDirectory()&&!f.mkdirs()&&!f.isDirectory())throw new IOException("Cannot create job directory");if(Files.isSymbolicLink(f.toPath()))throw new IOException("Unsafe job directory");}
    static String profile(OutputProfile p){return p==null?"-":p.edge+":"+p.quality+":"+p.targetKiB;}
    static OutputProfile parseProfile(String s,String purpose){if(s.equals("-"))return null;String[] x=s.split(":",-1);if(x.length!=3)throw new IllegalArgumentException("Invalid profile");return new OutputProfile(purpose,Integer.parseInt(x[0]),Integer.parseInt(x[1]),Integer.parseInt(x[2]));}
    private File jobFile(String id){return new File(jobs,id+".job");}
    private File releasedFile(String id){return new File(jobs,id+".release");}
    File original(Job j){return new File(originals,j.id+".jpg");}
    private static String readSmall(File f)throws IOException{if(!f.isFile()||Files.isSymbolicLink(f.toPath())||f.length()>2048)throw new IOException("Invalid job record");return new String(Files.readAllBytes(f.toPath()),StandardCharsets.UTF_8).trim();}
    private Job read(File f)throws IOException{
        try{String[] v=readSmall(f).split("\t",-1);if(v.length!=10||!v[0].equals("1")||!f.getName().equals(v[1]+".job"))throw new IOException("Job identity mismatch");Policy p=new Policy(Mode.valueOf(v[7]),parseProfile(v[8],"delivery"),parseProfile(v[9],"print"));return new Job(v[1],Long.parseLong(v[2]),Integer.parseInt(v[3]),Integer.parseInt(v[4]),Integer.parseInt(v[5]),Long.parseLong(v[6]),p);}catch(IllegalArgumentException e){throw new IOException("Malformed automatic output job",e);}
    }
    List<Job> list()throws IOException{
        File[] files=jobs.listFiles((d,n)->n.matches("[a-f0-9]{64}\\.job"));if(files==null||files.length>MAX_JOBS)throw new IOException("Automatic job cap or unreadable directory");List<Job> result=new ArrayList<>();for(File f:files)result.add(read(f));result.sort(Comparator.comparingLong((Job j)->j.created).thenComparing(j->j.id));return result;
    }
    // A new run must not replace prior policy; re-observed originals retain the original job contract.
    Job register(File source,JpegStructure.Report structure,Policy p)throws IOException{ synchronized(REGISTER_LOCK){
        if(p.mode==Mode.ORIGINAL)return null;String id=OutputStore.sourceId(source);if(!source.getCanonicalFile().getParentFile().equals(originals.getCanonicalFile()))throw new IOException("Wrong original root");
        File dest=jobFile(id);if(dest.exists()){Job old=read(dest);if(old.bytes!=source.length())throw new IOException("Job source length conflict");return old;}
        File[] files=jobs.listFiles((d,n)->n.matches("[a-f0-9]{64}\\.job"));if(files==null||files.length>=MAX_JOBS)throw new IOException("Automatic job limit; original retained");
        if(structure==null||!structure.accepted())throw new IOException("Validated source report required");Job j=new Job(id,source.length(),structure.width,structure.height,structure.orientation,System.currentTimeMillis(),p);
        atomicText(dest,j.row()+"\n");return j;
    }}
    private void atomicText(File dest,String body)throws IOException{
        File tmp=File.createTempFile("part-",".tmp",dest.getParentFile());try{try(FileOutputStream o=new FileOutputStream(tmp)){o.write(body.getBytes(StandardCharsets.UTF_8));o.getFD().sync();}Files.move(tmp.toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE);syncDirectory(dest.getParentFile());}finally{Files.deleteIfExists(tmp.toPath());}
    }
    private void syncDirectory(File f)throws IOException{directorySync.sync(f);}
    static void hostDirectorySync(File f)throws IOException{try(FileChannel c=FileChannel.open(f.toPath(),StandardOpenOption.READ)){c.force(true);}catch(UnsupportedOperationException e){throw new IOException("Directory sync not supported; original retained",e);}}
    boolean needsWork(Job j){return original(j).isFile()&&(!outputs.mayBeStored(j.id,j.policy.delivery)||(j.policy.print!=null&&!outputs.mayBeStored(j.id,j.policy.print)));}
    List<OutputStore.Result> verified(Job j,JpegStructure.Check guard)throws IOException{
        List<OutputStore.Result> result=new ArrayList<>();OutputStore.Result delivery=outputs.stored(j.id,j.bytes,j.policy.delivery,j.width,j.height,j.orientation,guard);if(delivery==null)return result;result.add(delivery);
        if(j.policy.print!=null){OutputStore.Result print=outputs.stored(j.id,j.bytes,j.policy.print,j.width,j.height,j.orientation,guard);if(print==null)return result;result.add(print);}return result;
    }
    boolean complete(Job j,List<OutputStore.Result> r){return r.size()==(j.policy.print==null?1:2);}
    List<OutputStore.Result> process(Job j,EncoderFactory encoder,JpegStructure.Check guard)throws IOException{
        guard.check();File source=original(j);if(!source.isFile())throw new IOException("Source unavailable; inspect retained outputs");
        if(source.length()!=j.bytes)throw new IOException("Source size mismatch");OutputStore.checkSource(source);JpegStructure.Report s=JpegStructure.scan(source,guard);if(!s.accepted()||s.width!=j.width||s.height!=j.height||s.orientation!=j.orientation)throw new IOException("Source metadata mismatch");
        outputs.create(source,j.policy.delivery,encoder.encoder(source),guard);if(j.policy.print!=null)outputs.create(source,j.policy.print,encoder.encoder(source),guard);
        List<OutputStore.Result> result=verified(j,guard);if(!complete(j,result))throw new IOException("Required derivative missing; original retained");return result;
    }
    // Explicit post-capture SD confirmation only. Never delete camera data, unregistered files or BOTH originals.
    // Sync image + metadata + containing dirs before writing release evidence, then remove ONLY the exact local source.
    boolean releaseOriginal(Job j,String independentlyVerifiedSha,JpegStructure.Check guard)throws IOException{
        if(!j.id.equals(independentlyVerifiedSha)||j.policy.mode!=Mode.OPTIMIZED)return false;
        guard.check();File source=original(j);if(!source.exists())return false;
        List<OutputStore.Result> ready=verified(j,guard);if(!complete(j,ready))return false;
        OutputStore.checkSource(source);if(source.length()!=j.bytes)throw new IOException("Original changed");
        StringBuilder evidence=new StringBuilder("v1\t").append(j.id).append("\tSD-retention-confirmed");
        for(OutputStore.Result r:ready){guard.check();File parent=r.file.getParentFile();try(FileChannel image=FileChannel.open(r.file.toPath(),StandardOpenOption.WRITE);FileChannel meta=FileChannel.open(new File(parent,"result.tsv").toPath(),StandardOpenOption.WRITE)){image.force(true);meta.force(true);}syncDirectory(parent);syncDirectory(parent.getParentFile());syncDirectory(parent.getParentFile().getParentFile());evidence.append('\t').append(r.hash);}
        File marker=releasedFile(j.id);String row=evidence.toString();if(marker.exists()){if(!readSmall(marker).equals(row))throw new IOException("Release evidence mismatch");syncDirectory(jobs);}else atomicText(marker,row+"\n");
        syncDirectory(jobs.getParentFile());guard.check();OutputStore.checkSource(source);Files.delete(source.toPath());syncDirectory(originals);return true;
    }
    String status(Job j,List<OutputStore.Result> ready)throws IOException{
        if(original(j).isFile())return complete(j,ready)?(j.policy.mode==Mode.OPTIMIZED?"READY_SD_CONFIRM":"READY_BOTH"):"PENDING";
        if(j.policy.mode!=Mode.OPTIMIZED||!complete(j,ready)||!releasedFile(j.id).exists())return "SOURCE_MISSING";
        StringBuilder row=new StringBuilder("v1\t").append(j.id).append("\tSD-retention-confirmed");for(OutputStore.Result r:ready)row.append('\t').append(r.hash);
        return readSmall(releasedFile(j.id)).equals(row.toString())?"OPTIMIZED_ONLY":"RELEASE_EVIDENCE_INVALID";
    }
}
