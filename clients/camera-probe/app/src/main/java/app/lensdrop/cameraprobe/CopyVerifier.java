package app.lensdrop.cameraprobe;

import java.io.*;
import java.nio.file.*;
import java.security.*;

/** Only local probe copies are modified. No camera write API is part of this class. */
public final class CopyVerifier {
    public static final long LIMIT=64L*1024*1024, RESERVE=128L*1024*1024;
    private CopyVerifier() {}
    private static boolean cleaned;
    // First worker use in a fresh process: remove only abandoned probe temp files, never committed JPEGs.
    static synchronized void cleanAbandonedOnce(File dir)throws IOException{if(cleaned)return;File[] files=dir.listFiles();if(files==null)throw new IOException("Cannot inspect private probe files");for(File f:files)if(f.getName().matches("(raw|probe)-[0-9]+\\.part"))Files.deleteIfExists(f.toPath());cleaned=true;}
    public static boolean jpegName(String name) { return name!=null && name.toLowerCase(java.util.Locale.ROOT).matches(".*\\.jpe?g"); }
    public static void checkSize(long size,long free) throws IOException {
        if(size<4||size>LIMIT) throw new IOException("JPEG size outside 4 bytes to 64 MiB");
        if(free < size+RESERVE) throw new IOException("Phone storage reserve too low");
    }
    public static String hash(File f,long size) throws IOException {
        if(size<4||size>LIMIT||f.length()!=size) throw new IOException("Length mismatch");
        JpegStructure.Report structure=JpegStructure.scan(f);if(structure.verdict!=JpegStructure.Verdict.COMPLETE)throw new IOException(structure.toString());
        return rawHash(f,size);
    }
    public static String rawHash(File f,long size) throws IOException {
        if(size<1||size>LIMIT||f.length()!=size)throw new IOException("Raw length mismatch");
        final MessageDigest md;
        try { md=MessageDigest.getInstance("SHA-256"); } catch(NoSuchAlgorithmException e) { throw new AssertionError(e); }
        long n=0;try(InputStream in=new FileInputStream(f)){byte[] b=new byte[65536];int k;while((k=in.read(b))!=-1){n+=k;if(n>size)throw new IOException("Length changed");md.update(b,0,k);}}
        if(n!=size)throw new IOException("Length changed");
        StringBuilder hex=new StringBuilder(64);for(byte v:md.digest()){hex.append(Character.forDigit((v>>>4)&15,16));hex.append(Character.forDigit(v&15,16));}return hex.toString();
    }
    public static File commit(File part,File folder,long size) throws IOException {
        String sha=hash(part,size);return commitChecked(part,folder,size,sha);
    }
    // Caller performed structural + Android decoder validation; recheck exact bytes before rename.
    static File commitChecked(File part,File folder,long size,String sha)throws IOException{
        if(!rawHash(part,size).equals(sha))throw new IOException("Payload changed before commit");File dst=new File(folder,sha+".jpg");
        if(dst.exists()){if(!rawHash(dst,size).equals(sha))throw new IOException("Existing local copy failed verification");Files.delete(part.toPath());return dst;}
        // Same private filesystem; one worker, content-addressed target. Atomic rename or fail safely.
        Files.move(part.toPath(),dst.toPath(),StandardCopyOption.ATOMIC_MOVE);return dst;
    }
}
