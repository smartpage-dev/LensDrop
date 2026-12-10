package app.lensdrop.transfer.usb;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Opt-in retention of exact received bytes. Private storage only. No silent eviction. */
final class Quarantine {
    static final int MAX_FILES=3; static final long MAX_BYTES=192L*1024*1024;
    private final File folder; Quarantine(File folder){this.folder=folder;}
    File keep(File raw,String sha,String evidence,boolean optedIn)throws IOException{
        if(!optedIn)return null;if(raw.length()<1||raw.length()>CopyVerifier.LIMIT)throw new IOException("diagnostic size cap");
        if(!sha.matches("[a-f0-9]{64}")||!CopyVerifier.rawHash(raw,raw.length()).equals(sha))throw new IOException("diagnostic hash mismatch");
        if(!folder.isDirectory()&&!folder.mkdirs())throw new IOException("diagnostic folder unavailable");
        File dst=new File(folder,sha+".bin"),meta=new File(folder,sha+".json");File[] existing=folder.listFiles();if(existing==null)throw new IOException("diagnostic folder unreadable");
        if(dst.exists()&&meta.exists()&&CopyVerifier.rawHash(dst,dst.length()).equals(sha))return dst;
        int n=0;long bytes=0;for(File f:existing){if(f.getName().endsWith(".bin")){n++;bytes+=f.length();}}
        if(n>=MAX_FILES||bytes+raw.length()>MAX_BYTES||dst.exists()||meta.exists())throw new IOException("Diagnostic retention full or incomplete record; export/delete explicitly");
        if(folder.getUsableSpace()<raw.length()+CopyVerifier.RESERVE)throw new IOException("Diagnostic storage reserve too low");
        File part=File.createTempFile("meta-",".tmp",folder);boolean moved=false,complete=false;
        try{String json="{\"sha256\":\""+sha+"\",\"bytes\":"+raw.length()+",\"recordedEpochMs\":"+System.currentTimeMillis()+",\"evidence\":\""+escape(evidence)+"\"}\n";try(FileOutputStream out=new FileOutputStream(part)){out.write(json.getBytes(StandardCharsets.UTF_8));out.getFD().sync();}
            Files.move(raw.toPath(),dst.toPath(),StandardCopyOption.ATOMIC_MOVE);moved=true;Files.move(part.toPath(),meta.toPath(),StandardCopyOption.ATOMIC_MOVE);complete=true;return dst;
        }finally{Files.deleteIfExists(part.toPath());if(moved&&!complete)Files.deleteIfExists(dst.toPath());}
    }
    private static String escape(String s){StringBuilder b=new StringBuilder();for(int i=0;i<s.length();i++){char c=s.charAt(i);if(c=='"'||c=='\\')b.append('\\').append(c);else if(c<32)b.append(String.format(Locale.ROOT,"\\u%04x",(int)c));else b.append(c);}return b.toString();}
    List<File> payloads(){File[] files=folder.listFiles((d,n)->n.matches("[a-f0-9]{64}\\.bin"));if(files==null)return Collections.emptyList();Arrays.sort(files,Comparator.comparingLong(File::lastModified).reversed());return Arrays.asList(files);}
    void clear()throws IOException{File[] files=folder.listFiles();if(files==null)return;for(File f:files)if(f.getName().matches("[a-f0-9]{64}\\.(bin|json)")||f.getName().matches("meta-.*\\.tmp"))Files.deleteIfExists(f.toPath());}
}
