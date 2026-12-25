package app.lensdrop.transfer.usb;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Historical PTP handles are evidence only. Recovery is a separate, explicit local operation. */
final class RecoveryLedger {
    static final String NAME="recovery-v1.tsv";
    static final int MAX_ROWS=2000;
    static final long MAX_BYTES=1024L*1024;
    static final String HEADER="type\tphone_ms\trun\thandle\tsha256\tbytes\tname_b64\torigin\n";
    interface Sync {void directory(File dir)throws IOException;}
    static final class Gap {
        final String run,handle,meta;final long time;final boolean rejected;
        Gap(String r,String h,long t,String m,boolean failed){run=r;handle=h;time=t;meta=m;rejected=failed;}
        String key(){return run+"/"+handle;}
        String label(){return run+" · "+handle+(rejected?" · rejected":" · pending")+(meta.isEmpty()?" · no recorded filename/metadata":" · "+meta);}
    }
    static final class Import {
        final String sha,name,origin;final long bytes;
        Import(String s,long b,String n,String o){sha=s;bytes=b;name=n;origin=o;}
    }
    static final class History {
        final LinkedHashMap<String,Gap> gaps=new LinkedHashMap<>();final Set<String> priorSaved=new HashSet<>();
    }
    private static final Object WRITE_LOCK=new Object();
    final File file;final Sync sync;
    final LinkedHashMap<String,Import> imports=new LinkedHashMap<>();
    final LinkedHashMap<String,String> links=new LinkedHashMap<>();
    private String content=HEADER;private int rows;
    RecoveryLedger(File folder,Sync sync)throws IOException{file=new File(folder,NAME);this.sync=sync;if(file.exists())read();}
    static boolean sha(String v){return v!=null&&v.matches("[a-f0-9]{64}");}
    static boolean run(String v){return v!=null&&v.matches("run-[0-9]+\\.tsv");}
    static boolean handle(String v){return v!=null&&v.matches("[a-f0-9]{8}")&&!v.equals("00000000")&&!v.equals("ffffffff");}
    static String safe(String s){if(s==null)return "";String n=s.replaceAll("[\\p{Cntrl}]"," ");return n.substring(0,Math.min(160,n.length()));}
    static String encode(String s){return Base64.getUrlEncoder().withoutPadding().encodeToString(safe(s).getBytes(StandardCharsets.UTF_8));}
    static String decode(String s)throws IOException{try{return safe(new String(Base64.getUrlDecoder().decode(s),StandardCharsets.UTF_8));}catch(IllegalArgumentException e){throw new IOException("Invalid recovery name",e);}}
    static History history(File journals)throws IOException{
        History h=new History();for(File f:AutoJournal.list(journals)){
            byte[] data=Files.readAllBytes(f.toPath());if(data.length>AutoJournal.MAX_BYTES)throw new IOException("Journal cap");String[] lines=new String(data,StandardCharsets.UTF_8).split("\n",-1);
            Map<String,Long> pending=new LinkedHashMap<>();Map<String,String> meta=new HashMap<>();Set<String> rejected=new HashSet<>();boolean ended=false,manualRecovery=false;
            // Ignore a torn final line and preserve original journal; never infer from handle number.
            for(int i=0;i<lines.length-1;i++){String[] v=lines[i].split("\t",4);if(v.length!=4||!v[0].matches("[0-9]+")||ended)continue;String st=v[1],id=v[2];if(st.equals("END")){ended=true;continue;}if(st.equals("CONFIG")&&id.equals("-")&&v[3].equals("recoverySelection=currentInventory"))manualRecovery=true;if(!handle(id))continue;
                if(st.equals("PENDING")){try{pending.putIfAbsent(id,Long.parseLong(v[0]));}catch(NumberFormatException e){throw new IOException("Invalid journal timestamp",e);}}
                else if(st.equals("CONFIG")&&v[3].startsWith("recoveryMeta=")&&pending.containsKey(id))meta.put(id,v[3].substring(13));
                else if(st.equals("SAVED")||st.equals("DUPLICATE")||st.equals("MANUAL_SAVED")||st.equals("MANUAL_DUPLICATE")){if(pending.remove(id)!=null){String hash=v[3].split(" ",2)[0];if(sha(hash)&&!(manualRecovery&&st.startsWith("MANUAL_")))h.priorSaved.add(hash);}rejected.remove(id);}
                else if(st.equals("SKIPPED")){pending.remove(id);rejected.remove(id);}
                else if(st.equals("REJECTED")||st.equals("MANUAL_REJECTED")){if(pending.containsKey(id))rejected.add(id);}
            }
            for(Map.Entry<String,Long> e:pending.entrySet()){Gap g=new Gap(f.getName(),e.getKey(),e.getValue(),meta.getOrDefault(e.getKey(),""),rejected.contains(e.getKey()));h.gaps.put(g.key(),g);}
        }return h;
    }
    private void read()throws IOException{
        if(!file.isFile()||Files.isSymbolicLink(file.toPath())||file.length()>MAX_BYTES)throw new IOException("Invalid recovery ledger");String text=new String(Files.readAllBytes(file.toPath()),StandardCharsets.UTF_8);if(!text.startsWith(HEADER)||!text.endsWith("\n"))throw new IOException("Incomplete recovery ledger; keep evidence");
        String[] lines=text.substring(HEADER.length()).split("\n",-1);for(int i=0;i<lines.length-1;i++){if(++rows>MAX_ROWS)throw new IOException("Recovery ledger row cap");String[] v=lines[i].split("\t",-1);if(v.length!=8||!v[1].matches("[0-9]+")||!sha(v[4]))throw new IOException("Malformed recovery ledger");long b;try{b=Long.parseLong(v[5]);}catch(NumberFormatException e){throw new IOException("Malformed size",e);}if(b<4||b>CopyVerifier.LIMIT)throw new IOException("Invalid recovery size");
            if(v[0].equals("IMPORT")&&v[2].equals("-")&&v[3].equals("-")&&(v[7].equals("SD_SELECTED")||v[7].equals("CAMERA_SELECTED"))&&!imports.containsKey(v[4]))imports.put(v[4],new Import(v[4],b,decode(v[6]),v[7]));
            else if(v[0].equals("LINK")&&run(v[2])&&handle(v[3])&&v[7].equals("OPERATOR_CONFIRMED")&&v[6].isEmpty()&&imports.containsKey(v[4])&&imports.get(v[4]).bytes==b&&!links.containsKey(v[2]+"/"+v[3])&&!links.containsValue(v[4]))links.put(v[2]+"/"+v[3],v[4]);
            else throw new IOException("Conflicting recovery record");
        }content=text;
    }
    private void append(String row)throws IOException{synchronized(WRITE_LOCK){
        if(file.exists()){if(!file.isFile()||Files.isSymbolicLink(file.toPath())||file.length()>MAX_BYTES||!new String(Files.readAllBytes(file.toPath()),StandardCharsets.UTF_8).equals(content))throw new IOException("Recovery evidence changed; refresh and retry");}else if(rows!=0)throw new IOException("Recovery evidence missing; refresh and retry");
        if(rows>=MAX_ROWS)throw new IOException("Recovery ledger cap");String next=content+row+"\n";byte[] b=next.getBytes(StandardCharsets.UTF_8);if(b.length>MAX_BYTES)throw new IOException("Recovery ledger cap");File dir=file.getParentFile();if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Recovery directory unavailable");if(Files.isSymbolicLink(dir.toPath()))throw new IOException("Unsafe recovery directory");File part=File.createTempFile("recovery-",".part",dir);
        try{try(FileOutputStream out=new FileOutputStream(part)){out.write(b);out.getFD().sync();}Files.move(part.toPath(),file.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);sync.directory(dir);sync.directory(dir.getParentFile());content=next;rows++;}finally{Files.deleteIfExists(part.toPath());}
    }}
    static boolean verified(File f,String hash,long bytes)throws IOException{return f.isFile()&&!Files.isSymbolicLink(f.toPath())&&f.length()==bytes&&CopyVerifier.rawHash(f,bytes).equals(hash);}
    void imported(File f,String display)throws IOException{imported(f,display,"SD_SELECTED");}
    void imported(File f,String display,String origin)throws IOException{
        if(!origin.equals("SD_SELECTED")&&!origin.equals("CAMERA_SELECTED"))throw new IOException("Invalid recovery origin");
        String name=f.getName(),id=name.endsWith(".jpg")?name.substring(0,name.length()-4):"";if(!sha(id)||!verified(f,id,f.length())||!JpegStructure.scan(f).accepted())throw new IOException("Recovery original missing or changed");if(imports.containsKey(id))return;
        sync.directory(f.getParentFile());sync.directory(f.getParentFile().getParentFile());append("IMPORT\t"+System.currentTimeMillis()+"\t-\t-\t"+id+"\t"+f.length()+"\t"+encode(display)+"\t"+origin);imports.put(id,new Import(id,f.length(),safe(display),origin));
    }
    void link(History h,String key,String id,File originals)throws IOException{
        Gap g=h.gaps.get(key);Import imp=imports.get(id);if(g==null||imp==null||links.containsKey(key)||links.containsValue(id)||h.priorSaved.contains(id))throw new IOException("Recovery association is missing, used or already journaled as saved");
        File file=new File(originals,id+".jpg");if(!verified(file,id,imp.bytes))throw new IOException("Recovered original must still be present and verified");
        java.util.regex.Matcher m=java.util.regex.Pattern.compile(".* \\| ([0-9]+) bytes \\| ([0-9]+)x([0-9]+)$").matcher(g.meta);if(m.matches()){JpegStructure.Report r=JpegStructure.scan(file);try{long size=Long.parseLong(m.group(1));int w=Integer.parseInt(m.group(2)),height=Integer.parseInt(m.group(3));if(size!=imp.bytes||!r.accepted()||(w>0&&r.width!=w)||(height>0&&r.height!=height))throw new IOException("Original contradicts recorded size or dimensions; leave unresolved");}catch(NumberFormatException e){throw new IOException("Invalid recorded metadata",e);}}
        append("LINK\t"+System.currentTimeMillis()+"\t"+g.run+"\t"+g.handle+"\t"+id+"\t"+imp.bytes+"\t\tOPERATOR_CONFIRMED");links.put(key,id);
    }
    static boolean linked(History h,RecoveryLedger ledger,Gap g,File originals)throws IOException{String id=ledger.links.get(g.key());Import imp=ledger.imports.get(id);return imp!=null&&!h.priorSaved.contains(id)&&verified(new File(originals,id+".jpg"),id,imp.bytes);}
}
