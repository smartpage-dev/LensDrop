package app.lensdrop.transfer.usb;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** One append-only, fsynced journal per armed acquisition run. No persisted handle is replayed. */
final class AutoJournal implements Closeable {
    static final int MAX_RUNS=128, MAX_HANDLES=1000;
    static final long MAX_BYTES=1024L*1024;
    final File file;
    private final FileOutputStream out;
    private boolean failed,closed;
    private long bytes;
    private AutoJournal(File f)throws IOException{file=f;out=new FileOutputStream(f,true);}
    static AutoJournal begin(File folder,String commit)throws IOException{
        if(!folder.isDirectory()&&!folder.mkdirs())throw new IOException("Acquisition journal directory unavailable");
        if(list(folder).size()>=MAX_RUNS)throw new IOException("Acquisition journal limit reached; retain/export evidence before further tests");
        File f=File.createTempFile("run-",".tsv",folder);AutoJournal j=new AutoJournal(f);
        try{j.record("BEGIN","-",commit);return j;}catch(IOException|RuntimeException e){j.close();throw e;}
    }
    static List<File> list(File folder)throws IOException{
        if(!folder.exists())return Collections.emptyList();File[] fs=folder.listFiles((d,n)->n.matches("run-[0-9]+\\.tsv"));
        if(fs==null||fs.length>MAX_RUNS)throw new IOException("Acquisition journal directory limit or read failure");
        for(File f:fs)if(!f.isFile()||Files.isSymbolicLink(f.toPath())||f.length()>MAX_BYTES)throw new IOException("Invalid acquisition journal");
        Arrays.sort(fs,Comparator.comparingLong(File::lastModified).thenComparing(File::getName));return Arrays.asList(fs);
    }
    void record(String state,int handle,String detail)throws IOException{record(state,String.format(Locale.ROOT,"%08x",handle),detail);}
    void record(String state,String handle,String detail)throws IOException{
        if(failed||closed)throw new IOException("Journal unavailable; acquisition stopped");
        if(!state.matches("[A-Z_]+")||!handle.matches("-|[0-9a-f]{8}"))throw new IOException("Invalid journal record");
        String safe=detail==null?"":detail.replaceAll("[\\p{Cntrl}]"," ");if(safe.length()>512)safe=safe.substring(0,512);
        byte[] line=(System.currentTimeMillis()+"\t"+state+"\t"+handle+"\t"+safe+"\n").getBytes(StandardCharsets.UTF_8);
        if(bytes+line.length>MAX_BYTES){failed=true;throw new IOException("Journal byte cap; acquisition stopped");}
        try{out.write(line);out.flush();out.getFD().sync();bytes+=line.length;}catch(IOException e){failed=true;throw e;}
    }
    @Override public void close()throws IOException{if(!closed){closed=true;out.close();}}
    static final class Summary {
        int runs,interrupted,pending,saved,duplicates,rejected,skipped,unarmed,gaps,manualSaved,manualDuplicates,manualRejected;
        String text(){return "Journal: "+runs+" run(s) · "+saved+" new saved · "+duplicates+" duplicate bytes · "+rejected+" failed · "+skipped+" non-JPEG · "+pending+" unresolved handle(s) · "+interrupted+" interrupted/uncertain run(s) · "+unarmed+" pre-arm notifications excluded · "+manualSaved+" manual saved · "+manualDuplicates+" manual duplicates · "+manualRejected+" manual rejected. Reconcile with SD originals; no stale handle replay.";}
    }
    static Summary inspect(File folder)throws IOException{
        Summary s=new Summary();for(File f:list(folder)){s.runs++;byte[] b=Files.readAllBytes(f.toPath());if(b.length>MAX_BYTES)throw new IOException("Journal grew outside cap");
            String[] lines=new String(b,StandardCharsets.UTF_8).split("\n",-1);boolean complete=b.length>0&&b[b.length-1]=='\n',began=false,ended=false,gap=false;Map<String,String> states=new HashMap<>();
            // A torn final record is never treated as committed, even if it resembles a terminal state.
            for(int i=0;i<lines.length-1;i++){String[] fields=lines[i].split("\t",4);if(fields.length!=4||!fields[0].matches("[0-9]+")||!fields[2].matches("-|[0-9a-f]{8}")||ended){gap=true;continue;}String st=fields[1],h=fields[2];
                switch(st){case "BEGIN":if(began||i!=0)gap=true;began=true;break;case "ARMED":break;case "PRE_ARM":s.unarmed++;break;case "DUP_EVENT":case "OTHER_EVENT":case "CONFIG":case "RESOURCE":case "METRIC":break;
                    case "PENDING":if(states.putIfAbsent(h,"PENDING")!=null)gap=true;break;case "TRY":if(!"PENDING".equals(states.get(h)))gap=true;break;
                    case "SAVED":case "DUPLICATE":case "REJECTED":case "SKIPPED":if(!"PENDING".equals(states.get(h)))gap=true;else{states.put(h,st);if(st.equals("SAVED"))s.saved++;else if(st.equals("DUPLICATE"))s.duplicates++;else if(st.equals("REJECTED"))s.rejected++;else s.skipped++;}break;
                    case "MANUAL_SAVED":case "MANUAL_DUPLICATE":case "MANUAL_REJECTED":if(!"PENDING".equals(states.get(h)))gap=true;else{states.put(h,st);if(st.equals("MANUAL_SAVED"))s.manualSaved++;else if(st.equals("MANUAL_DUPLICATE"))s.manualDuplicates++;else s.manualRejected++;}break;
                    case "GAP":gap=true;break;case "END":ended=true;break;default:gap=true;
                }
            }
            for(String st:states.values())if(st.equals("PENDING"))s.pending++;
            if(gap)s.gaps++;if(!complete||!began||!ended||gap||states.containsValue("PENDING"))s.interrupted++;
        }return s;
    }
}
