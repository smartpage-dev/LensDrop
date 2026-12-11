package app.lensdrop.transfer.usb;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;

/** Event-scoped immutable capture registry. Each observed capture has its own UUID, independent of byte identity.
 * Automatic QR targets are persisted here before shared delivery-queue admission. */
final class BetaCaptureStore {
    static final long CAP = 8L*1024*1024*1024; // global private USB budget, no eviction
    static final int MAX_CAPTURE = 3000;
    interface Sync { void directory(File f) throws IOException; }
    final File global, root, masters, records, derivatives, journals;
    final String scope;
    private final Sync sync;
    volatile long budget=4L*1024*1024*1024;
    void budget(long value){if(value!=1024L*1024*1024&&value!=4L*1024*1024*1024&&value!=CAP)throw new IllegalArgumentException("Invalid storage budget");budget=value;}
    static final class Capture {
        final String id,session,source,name,hash,scope; final long time,bytes; final int width,height,orientation;
        final BetaOutputPolicy policy; final boolean autoUpload; final String autoDelivery;
        Capture(String id,String session,String source,String name,String hash,String scope,long time,long bytes,int w,int h,int o,BetaOutputPolicy policy) throws IOException {this(id,session,source,name,hash,scope,time,bytes,w,h,o,policy,false);}
        Capture(String id,String session,String source,String name,String hash,String scope,long time,long bytes,int w,int h,int o,BetaOutputPolicy policy,boolean autoUpload) throws IOException {
            this(id,session,source,name,hash,scope,time,bytes,w,h,o,policy,autoUpload,"");
        }
        Capture(String id,String session,String source,String name,String hash,String scope,long time,long bytes,int w,int h,int o,BetaOutputPolicy policy,boolean autoUpload,String autoDelivery) throws IOException {
            try { UUID.fromString(id); UUID.fromString(session); } catch(IllegalArgumentException e){throw new IOException("Invalid capture identity",e);}
            if(!hash.matches("[a-f0-9]{64}")||scope.isEmpty()||bytes<4||bytes>CopyVerifier.LIMIT||w<1||h<1||(long)w*h>100_000_000L||o<0||o>8||time<0||!Arrays.asList("USB","RECOVERED_SD","RECOVERED_LOCAL").contains(source))throw new IOException("Invalid capture record");
            this.id=id;this.session=session;this.source=source;this.name=name;this.hash=hash;this.scope=scope;this.time=time;this.bytes=bytes;this.width=w;this.height=h;this.orientation=o;this.policy=policy;this.autoUpload=autoUpload;this.autoDelivery=autoDelivery;
            if(autoDelivery==null||!autoDelivery.isEmpty()&&(!source.equals("USB")||autoUpload||!(autoDelivery.equals("single")||autoDelivery.matches("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}"))))throw new IOException("Invalid automatic guest target");if(autoUpload&&!source.equals("USB"))throw new IOException("Recovered captures require explicit upload selection");
        }
        String line(){String old=String.join("\t",autoDelivery.isEmpty()?"2":"3",id,session,source,enc(name),hash,enc(scope),""+time,""+bytes,""+width,""+height,""+orientation,policy.mode.name(),BetaOutputPolicy.profile(policy.delivery),BetaOutputPolicy.profile(policy.print),autoUpload?"1":"0");return autoDelivery.isEmpty()?old:old+"\t"+autoDelivery;}
    }
    BetaCaptureStore(File global,String scope,Sync sync)throws IOException {this(global,scope,sync,true);}
    BetaCaptureStore(File global,String scope,Sync sync,boolean create)throws IOException {
        if(scope==null||scope.isEmpty()||scope.length()>1024)throw new IOException("Join/select an event first");
        this.global=global;this.scope=scope;this.sync=sync;
        root=new File(global,key(scope));
        masters=new File(root,"masters");records=new File(root,"captures");derivatives=new File(root,"variants");journals=new File(root,"journals");
        if(create){for(File f:Arrays.asList(global,root,masters,records,derivatives,journals))mkdir(f);sync.directory(global.getParentFile());sync.directory(global);sync.directory(root);}
        else for(File f:Arrays.asList(global,root,masters,records,derivatives,journals))if(!f.isDirectory()||Files.isSymbolicLink(f.toPath()))throw new IOException("USB event registry unavailable");
    }
    private static void mkdir(File f)throws IOException {if(Files.isSymbolicLink(f.toPath())||(!f.isDirectory()&&!f.mkdirs()&&!f.isDirectory()))throw new IOException("Private USB storage unavailable");}
    private static String enc(String s){return Base64.getUrlEncoder().withoutPadding().encodeToString(s.getBytes(StandardCharsets.UTF_8));}
    private static String dec(String s){return new String(Base64.getUrlDecoder().decode(s),StandardCharsets.UTF_8);}
    static String key(String s){try{byte[] h=MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));StringBuilder b=new StringBuilder();for(byte v:h)b.append(String.format(Locale.ROOT,"%02x",v&255));return b.toString();}catch(Exception e){throw new IllegalStateException(e);}}
    void write(File dest,String text,boolean replace)throws IOException {
        File tmp=File.createTempFile("record-",".tmp",dest.getParentFile());
        try{try(FileOutputStream out=new FileOutputStream(tmp)){out.write(text.getBytes(StandardCharsets.UTF_8));out.getFD().sync();}
            if(replace)Files.move(tmp.toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            else {if(dest.exists())throw new IOException("Capture already exists");Files.move(tmp.toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE);}
            sync.directory(dest.getParentFile());
        }finally{Files.deleteIfExists(tmp.toPath());}
    }
    static String read(File f)throws IOException{if(!f.isFile()||Files.isSymbolicLink(f.toPath())||f.length()>8192)throw new IOException("Invalid USB registry record");return new String(Files.readAllBytes(f.toPath()),StandardCharsets.UTF_8).trim();}
    Capture readCapture(File f)throws IOException {
        try{String[] v=read(f).split("\t",-1);if(!((v.length==15&&v[0].equals("1"))||(v.length==16&&v[0].equals("2")&&(v[15].equals("0")||v[15].equals("1")))||(v.length==17&&v[0].equals("3")&&v[15].equals("0")&&!v[16].isEmpty()))||!f.getName().equals(v[1]+".capture")||!scope.equals(dec(v[6])))throw new IOException("Capture scope/identity mismatch");
            return new Capture(v[1],v[2],v[3],dec(v[4]),v[5],dec(v[6]),Long.parseLong(v[7]),Long.parseLong(v[8]),Integer.parseInt(v[9]),Integer.parseInt(v[10]),Integer.parseInt(v[11]),new BetaOutputPolicy(BetaOutputPolicy.Mode.valueOf(v[12]),BetaOutputPolicy.parseProfile(v[13],"delivery"),BetaOutputPolicy.parseProfile(v[14],"print")),v.length>=16&&v[15].equals("1"),v.length==17?v[16]:"");
        }catch(IllegalArgumentException e){throw new IOException("Malformed USB capture",e);}
    }
    private int captureCount()throws IOException {String[] fs=records.list((d,n)->n.endsWith(".capture"));if(fs==null)throw new IOException("Registry unreadable");return fs.length;}
    List<Capture> list()throws IOException {
        File[] fs=records.listFiles((d,n)->n.endsWith(".capture"));if(fs==null||fs.length>MAX_CAPTURE)throw new IOException("USB registry limit/read failure");List<Capture> out=new ArrayList<>();for(File f:fs)out.add(readCapture(f));out.sort(Comparator.comparingLong((Capture c)->c.time).thenComparing(c->c.id));return out;
    }
    File original(Capture c){if(!scope.equals(c.scope))throw new IllegalArgumentException("Wrong event");return new File(masters,c.hash+".jpg");}
    // A concurrent writer can atomically rename a staged file/directory while we traverse.
    // Its bounded reservation covers bytes omitted by that race; other read failures remain fatal.
    private static long used(File f)throws IOException {if(Files.isSymbolicLink(f.toPath()))throw new IOException("Unexpected USB storage link");if(f.isFile())return f.length();File[] fs=f.listFiles();if(fs==null){if(!Files.exists(f.toPath())&&Files.notExists(f.toPath()))return 0;throw new IOException("USB storage unreadable");}long n=0;for(File x:fs){n+=used(x);if(n>CAP)return n;}return n;}
    void capacity(long incoming)throws IOException {capacity(incoming,0);}
    void capacity(long incoming,long concurrentReserve)throws IOException {CopyVerifier.checkSize(incoming,global.getUsableSpace());if(!UsbLiveWork.fits(used(global),budget,global.getUsableSpace(),incoming,concurrentReserve)||captureCount()>=MAX_CAPTURE)throw new IOException("USB storage/capture limit reached. Export/retain files; no automatic deletion.");}
    Capture commit(String session,String source,String name,File file,JpegStructure.Report r,BetaOutputPolicy p)throws IOException {return commit(session,source,name,file,r,p,false);}
    Capture commit(String session,String source,String name,File file,JpegStructure.Report r,BetaOutputPolicy p,boolean autoUpload)throws IOException {
        return commit(session,source,name,file,r,p,autoUpload,"");
    }
    Capture commit(String session,String source,String name,File file,JpegStructure.Report r,BetaOutputPolicy p,boolean autoUpload,String autoDelivery)throws IOException {
        if(!file.getCanonicalFile().getParentFile().equals(masters.getCanonicalFile())||r==null||!r.accepted())throw new IOException("Validated master required");
        String hash=OutputStore.sourceId(file);if(!CopyVerifier.rawHash(file,file.length()).equals(hash))throw new IOException("Master changed before registry commit");
        if(captureCount()>=MAX_CAPTURE)throw new IOException("Capture limit; master retained for recovery");
        sync.directory(masters);Capture c=new Capture(UUID.randomUUID().toString(),session,source,name,hash,scope,System.currentTimeMillis(),file.length(),r.width,r.height,r.orientation,p,autoUpload,autoDelivery);
        write(new File(records,c.id+".capture"),c.line()+"\n",false);return c;
    }
    List<File> orphans()throws IOException {Set<String> known=new HashSet<>();for(Capture c:list())known.add(c.hash);File[] fs=masters.listFiles((d,n)->n.matches("[a-f0-9]{64}\\.jpg"));if(fs==null)throw new IOException("Master directory unavailable");List<File> o=new ArrayList<>();for(File f:fs)if(!known.contains(OutputStore.sourceId(f)))o.add(f);return o;}
    boolean known(String hash)throws IOException {for(Capture c:list())if(c.hash.equals(hash))return true;return false;}
    String state(Capture c)throws IOException {
        if(!original(c).isFile()||original(c).length()!=c.bytes)return "SOURCE_MISSING";
        if(c.policy.mode==BetaOutputPolicy.Mode.ORIGINAL)return "ORIGINAL_READY";
        File f=new File(records,c.id+".state");if(!f.exists())return "OUTPUT_PENDING";
        String s=read(f);if(s.startsWith("READY")){if(!quickVariant(c,c.policy.delivery)||(c.policy.print!=null&&!quickVariant(c,c.policy.print)))return "OUTPUT_MISSING";}
        return s;
    }
    private boolean quickVariant(Capture c,OutputProfile p){File dir=new File(derivatives,c.hash+"-"+p.key());File image=new File(dir,"image.jpg");return new File(dir,"result.tsv").isFile()&&image.isFile()&&image.length()>=4&&image.length()<=CopyVerifier.LIMIT;}
    OutputStore.Result variant(Capture c,OutputProfile p,JpegStructure.Check guard)throws IOException {if(p==null)throw new IOException("No requested variant");OutputStore.Result r=new OutputStore(derivatives).stored(c.hash,c.bytes,p,c.width,c.height,c.orientation,guard);if(r==null)throw new IOException("Requested variant is not ready");return r;}
    void retry(Capture c)throws IOException {if(c.policy.mode!=BetaOutputPolicy.Mode.ORIGINAL)write(new File(records,c.id+".state"),"OUTPUT_PENDING\n",true);}
    void failure(Capture c,String why)throws IOException {String safe=why.replaceAll("[\\p{Cntrl}]"," ");write(new File(records,c.id+".state"),"OUTPUT_FAILED: "+safe.substring(0,Math.min(safe.length(),240))+"\n",true);}
    void process(Capture c,BetaOutputPolicy.EncoderFactory encoder,JpegStructure.Check guard)throws IOException {process(c,encoder,guard,0);}
    void process(Capture c,BetaOutputPolicy.EncoderFactory encoder,JpegStructure.Check guard,long concurrentReserve)throws IOException {
        if(c.policy.mode==BetaOutputPolicy.Mode.ORIGINAL)return;guard.check();File f=original(c);if(f.length()!=c.bytes||!CopyVerifier.rawHash(f,c.bytes).equals(c.hash))throw new IOException("Master unavailable or changed");
        // Global budget checked conservatively before every derivative; never evict to make room.
        OutputStore os=new OutputStore(derivatives);List<OutputProfile> profiles=new ArrayList<>();profiles.add(c.policy.delivery);if(c.policy.print!=null)profiles.add(c.policy.print);
        boolean targets=true;
        for(OutputProfile p:profiles){guard.check();if(!os.mayBeStored(c.hash,p)&&!UsbLiveWork.fits(used(global),budget,global.getUsableSpace(),CopyVerifier.LIMIT+4096L,concurrentReserve))throw new IOException("Global USB storage cap/reserve");OutputStore.Result r=os.create(f,p,encoder.encoder(f),guard);File parent=r.file.getParentFile();for(File x:new File[]{r.file,new File(parent,"result.tsv")})try(RandomAccessFile fd=new RandomAccessFile(x,"rw")){fd.getFD().sync();}sync.directory(parent);sync.directory(derivatives);targets&=r.targetMet;}
        guard.check();String ready=c.policy.mode==BetaOutputPolicy.Mode.OPTIMIZED?"READY_RETAINED_MASTER":"READY_BOTH";write(new File(records,c.id+".state"),ready+(targets?"":" (target size missed)")+"\n",true);
    }
}
