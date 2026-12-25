package app.lensdrop.transfer.usb;

import java.io.*;
import java.util.*;

/** Experimental S9 policies. Persisted settings contain no camera identity or PTP handle. */
final class AcquisitionOptions {
    static final int FAST_MS=500, CONSERVATIVE_MS=2000;
    static final int DEFAULT_MIB=512;
    static final int[] CAPS={256,512,1024,2048};
    static final long MIB=1024L*1024;
    static int capacity(int requested){for(int c:CAPS)if(c==requested)return c;return DEFAULT_MIB;}
    static int delay(boolean fast,int attempt){return fast&&attempt==1?FAST_MS:CONSERVATIVE_MS;}
    static boolean reusePreflight(boolean verifiedS9,boolean enabled,int attempt,boolean matches,long ageMs){return verifiedS9&&enabled&&attempt==1&&matches&&ageMs>=0&&ageMs<=30000;}

    static boolean sameCamera(String original,String candidate){return usableSerial(original)&&usableSerial(candidate)&&original.equals(candidate);}
    private static boolean usableSerial(String serial){return serial!=null&&!serial.trim().isEmpty()&&serial.length()<=256&&!serial.matches("0+")&&!serial.equalsIgnoreCase("unknown")&&!serial.equalsIgnoreCase("null");}
    // The observed S9 2.1 ObjectInfo reported 00010001 although GetStorageIDs returned 00010000.
    // Read-only probe only, not a generic derivation or proof of a complete inventory.
    static int[] storageCandidates(String model,String firmware,int[] reported){
        if(reported==null)return null;LinkedHashSet<Integer> ids=new LinkedHashSet<>();
        for(int id:reported)if(ids.size()<4)ids.add(id);
        if("DC-S9".equalsIgnoreCase(model)&&"2.1".equals(firmware)&&ids.contains(0x00010000)&&!ids.contains(0x00010001)){
            LinkedHashSet<Integer> first=new LinkedHashSet<>();first.add(0x00010001);first.addAll(ids);ids=first;
        }
        return ids.stream().limit(4).mapToInt(Integer::intValue).toArray();
    }
    static void checkCapacity(long used,int count,long incoming,int capMiB,long usable)throws IOException{
        if(used<0||count<0||incoming<4||incoming>CopyVerifier.LIMIT||count>=CandidateArchive.MAX_FILES)throw new IOException("Probe file/count limit; export saved data first");
        long limit=capacity(capMiB)*MIB;if(used>limit||incoming>limit-used)throw new IOException("Configured probe storage limit; export files or raise limit. Nothing automatically deleted.");
        CopyVerifier.checkSize(incoming,usable);
    }
    static File folder(File base,int capMiB,long incoming)throws IOException{
        File dir=new File(base,"probe-jpegs");if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Cannot create private copy folder");
        CopyVerifier.cleanAbandonedOnce(dir);File[] files=dir.listFiles();if(files==null)throw new IOException("Cannot inspect private storage");
        long used=0;int count=0;for(File f:files){if(java.nio.file.Files.isSymbolicLink(f.toPath())||!f.isFile())throw new IOException("Unexpected private storage entry");used+=f.length();count++;}
        checkCapacity(used,count,incoming,capMiB,dir.getUsableSpace());return dir;
    }
}
