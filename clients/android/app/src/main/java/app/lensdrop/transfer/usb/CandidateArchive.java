package app.lensdrop.transfer.usb;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.zip.*;

/** Explicit local export of content-addressed candidate JPEGs; no diagnostic BINs, network or camera access. */
final class CandidateArchive {
    static final long MAX_BYTES=2048L*1024*1024;static final int MAX_FILES=1000;
    static List<File> list(File folder)throws IOException{
        if(!folder.exists())return Collections.emptyList();File[] files=folder.listFiles((d,n)->n.matches("[a-f0-9]{64}\\.jpg"));if(files==null)throw new IOException("Candidate folder unreadable");
        Arrays.sort(files,Comparator.comparing(File::getName));List<File> result=Arrays.asList(files);check(result);return result;
    }
    static long check(List<File> files)throws IOException{
        if(files.size()>MAX_FILES)throw new IOException("Candidate count cap");long total=0;Set<String> names=new HashSet<>();
        for(File f:files){String name=f.getName();long n=f.length();if(!f.isFile()||!name.matches("[a-f0-9]{64}\\.jpg")||!names.add(name)||n<4||n>CopyVerifier.LIMIT||java.nio.file.Files.isSymbolicLink(f.toPath())||!f.getCanonicalFile().getParentFile().equals(f.getParentFile().getCanonicalFile()))throw new IOException("Invalid candidate file");total+=n;if(total>MAX_BYTES)throw new IOException("Candidate byte cap");}return total;
    }
    static void write(List<File> files,OutputStream destination,JpegStructure.Check guard)throws IOException{
        write(files,destination,guard,Collections.emptyList());
    }
    static void write(List<File> files,OutputStream destination,JpegStructure.Check guard,List<File> journals)throws IOException{
        write(files,destination,guard,journals,null);
    }
    static void write(List<File> files,OutputStream destination,JpegStructure.Check guard,List<File> journals,File recovery)throws IOException{
        if(files.isEmpty())throw new IOException("No saved candidates");check(files);if(journals.size()>AutoJournal.MAX_RUNS)throw new IOException("Journal count cap");StringBuilder manifest=new StringBuilder("name\tbytes\tsha256\n");
        // Preflight all local names/hashes/structures before starting the archive; no .part/BIN records.
        for(File f:files){guard.check();String sha=f.getName().substring(0,64);if(!CopyVerifier.rawHash(f,f.length()).equals(sha)||!JpegStructure.scan(f,guard).accepted())throw new IOException("Candidate failed current local validation: "+sha.substring(0,12));}
        try(ZipOutputStream zip=new ZipOutputStream(destination)){
            zip.setLevel(0);byte[] buffer=new byte[65536];
            for(File f:files){guard.check();String sha=f.getName().substring(0,64);long expected=f.length(),n=0;MessageDigest md;
                try{md=MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException e){throw new AssertionError(e);}
                zip.putNextEntry(new ZipEntry("candidates/"+f.getName()));try(InputStream in=new FileInputStream(f)){int k;while((k=in.read(buffer))!=-1){guard.check();n+=k;if(n>expected)throw new IOException("Candidate grew during export");md.update(buffer,0,k);zip.write(buffer,0,k);}}
                StringBuilder hash=new StringBuilder(64);for(byte b:md.digest()){hash.append(Character.forDigit((b>>>4)&15,16));hash.append(Character.forDigit(b&15,16));}if(n!=expected||!sha.equals(hash.toString()))throw new IOException("Candidate changed during export");zip.closeEntry();manifest.append(f.getName()).append('\t').append(n).append('\t').append(sha).append('\n');
            }
            guard.check();zip.putNextEntry(new ZipEntry("manifest.tsv"));zip.write(manifest.toString().getBytes(StandardCharsets.UTF_8));zip.closeEntry();
            Set<String> journalNames=new HashSet<>();for(File f:journals){guard.check();if(!f.isFile()||java.nio.file.Files.isSymbolicLink(f.toPath())||!f.getName().matches("run-[0-9]+\\.tsv")||!journalNames.add(f.getName())||f.length()>AutoJournal.MAX_BYTES)throw new IOException("Invalid journal for export");long expected=f.length(),read=0;zip.putNextEntry(new ZipEntry("journals/"+f.getName()));try(InputStream in=new FileInputStream(f)){int n;while((n=in.read(buffer))!=-1){guard.check();read+=n;if(read>expected)throw new IOException("Journal changed during export");zip.write(buffer,0,n);}}if(read!=expected)throw new IOException("Journal changed during export");zip.closeEntry();}
            if(recovery!=null&&recovery.exists()){guard.check();if(!recovery.isFile()||java.nio.file.Files.isSymbolicLink(recovery.toPath())||!RecoveryLedger.NAME.equals(recovery.getName())||recovery.length()>RecoveryLedger.MAX_BYTES)throw new IOException("Invalid recovery evidence");new RecoveryLedger(recovery.getParentFile(),dir->{});byte[] data=java.nio.file.Files.readAllBytes(recovery.toPath());if(data.length>RecoveryLedger.MAX_BYTES)throw new IOException("Recovery ledger grew during export");zip.putNextEntry(new ZipEntry(RecoveryLedger.NAME));zip.write(data);zip.closeEntry();}
            zip.finish();
        }
    }
}
