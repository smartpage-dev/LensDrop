package app.lensdrop.cameraprobe;

import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import java.io.*;

/** Android-specific directory durability boundary; fail closed if the filesystem refuses it. */
final class AndroidOutputDurability {
    static void syncDirectory(File dir)throws IOException{
        FileDescriptor fd=null;
        try{fd=Os.open(dir.getAbsolutePath(),OsConstants.O_RDONLY|OsConstants.O_DIRECTORY|OsConstants.O_CLOEXEC,0);Os.fsync(fd);}
        catch(ErrnoException e){throw new IOException("Private directory sync failed; do not release original",e);}
        finally{if(fd!=null){try{Os.close(fd);}catch(ErrnoException ignored){/* sync outcome already known */}}}
    }
}
