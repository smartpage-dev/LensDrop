package app.lensdrop.cameraprobe;

import java.io.*;
import java.nio.file.*;
import java.security.*;

/** Only local probe copies are modified. No camera write API is part of this class. */
public final class CopyVerifier {
    public static final long LIMIT=64L*1024*1024, RESERVE=128L*1024*1024;
    private CopyVerifier() {}
    public static boolean jpegName(String name) { return name!=null && name.toLowerCase(java.util.Locale.ROOT).matches(".*\\.jpe?g"); }
    public static void checkSize(long size,long free) throws IOException {
        if(size<4||size>LIMIT) throw new IOException("JPEG size outside 4 bytes to 64 MiB");
        if(free < size+RESERVE) throw new IOException("Phone storage reserve too low");
    }
    public static String hash(File f,long size) throws IOException {
        if(size<4||size>LIMIT||f.length()!=size) throw new IOException("Length mismatch");
        final MessageDigest md;
        try { md=MessageDigest.getInstance("SHA-256"); } catch(NoSuchAlgorithmException e) { throw new AssertionError(e); }
        try(RandomAccessFile r=new RandomAccessFile(f,"r")) {
            if(r.readUnsignedByte()!=255||r.readUnsignedByte()!=216||r.readUnsignedByte()!=255) throw new IOException("Missing JPEG start marker");
            r.seek(size-2);if(r.readUnsignedByte()!=255||r.readUnsignedByte()!=217)throw new IOException("Missing JPEG end marker");
        }
        long n=0;try(InputStream in=new FileInputStream(f)){byte[] b=new byte[65536];int k;while((k=in.read(b))!=-1){n+=k;if(n>size)throw new IOException("Length changed");md.update(b,0,k);}}
        if(n!=size)throw new IOException("Length changed");
        StringBuilder hex=new StringBuilder(64);for(byte v:md.digest()){hex.append(Character.forDigit((v>>>4)&15,16));hex.append(Character.forDigit(v&15,16));}return hex.toString();
    }
    public static File commit(File part,File folder,long size) throws IOException {
        String sha=hash(part,size);File dst=new File(folder,sha+".jpg");
        if(dst.exists()){if(!hash(dst,size).equals(sha))throw new IOException("Existing local copy failed verification");Files.delete(part.toPath());return dst;}
        // Same private filesystem; one worker, content-addressed target. Atomic rename or fail safely.
        Files.move(part.toPath(),dst.toPath(),StandardCopyOption.ATOMIC_MOVE);return dst;
    }
}
