package app.lensdrop.cameraprobe;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Local, bounded inventory evidence. It is never a replay queue or proof of a complete SD card. */
final class RecoveryInventory {
    static final String NAME="latest-recovery-inventory.tsv";
    private static String field(String s){if(s==null)return "";String t=s.replaceAll("[\\p{Cntrl}]"," ");return t.substring(0,Math.min(255,t.length()));}
    static File write(File folder,List<ProbeEnumeration.Item> items,JpegStructure.Check guard)throws IOException{
        if(items.size()>ProbeEnumeration.MAX_OBJECTS)throw new IOException("Inventory outside cap");if(!folder.isDirectory()&&!folder.mkdirs())throw new IOException("Inventory folder unavailable");if(Files.isSymbolicLink(folder.toPath()))throw new IOException("Invalid inventory folder");
        StringBuilder out=new StringBuilder("# LensDrop bounded read-only candidate inventory; incomplete possible; handles valid only in originating session; no automatic replay\n# phoneTimeMs=").append(System.currentTimeMillis()).append("\nhandle\tstorage\tname\tcreated_camera\tmodified_camera\tbytes\twidth\theight\n");
        Set<Integer> seen=new HashSet<>();for(ProbeEnumeration.Item i:items){guard.check();if(!i.jpeg()||!seen.add(i.handle))throw new IOException("Invalid inventory candidate");out.append(String.format(Locale.ROOT,"%08x\t%08x\t%s\t%s\t%s\t%d\t%d\t%d\n",i.handle,i.storage,field(i.name),field(i.created),field(i.modified),i.size,i.width,i.height));}
        File part=File.createTempFile("inventory-",".part",folder),dest=new File(folder,NAME);try{try(FileOutputStream f=new FileOutputStream(part)){f.write(out.toString().getBytes(StandardCharsets.UTF_8));f.getFD().sync();}guard.check();Files.move(part.toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);return dest;}finally{Files.deleteIfExists(part.toPath());}
    }
}
