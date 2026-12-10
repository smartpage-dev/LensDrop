package app.lensdrop.transfer.usb;

import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import java.io.File;
import java.io.FileDescriptor;
import java.io.IOException;

/** Android-specific directory durability boundary; fail closed if the filesystem refuses it. */
final class AndroidOutputDurability {
    static void syncDirectory(File dir) throws IOException {
        FileDescriptor fd = null;
        try {
            // O_DIRECTORY is not exposed by Android's public Java SDK.
            // Reject symlink final components and avoid blocking on an unexpected FIFO.
            fd = Os.open(dir.getAbsolutePath(), OsConstants.O_RDONLY | OsConstants.O_CLOEXEC
                    | OsConstants.O_NOFOLLOW | OsConstants.O_NONBLOCK, 0);
            // Check the opened descriptor, not just the path, before fsync.
            if (!OsConstants.S_ISDIR(Os.fstat(fd).st_mode)) {
                throw new IOException("Private sync target is not a directory; do not release original");
            }
            Os.fsync(fd);
        } catch (ErrnoException e) {
            throw new IOException("Private directory sync failed; do not release original", e);
        } finally {
            if (fd != null) {
                try { Os.close(fd); }
                catch (ErrnoException ignored) { /* sync outcome already known */ }
            }
        }
    }
}
