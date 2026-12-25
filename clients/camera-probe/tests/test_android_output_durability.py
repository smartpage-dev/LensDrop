"""Host-side API-shaped mocks; NOT an Android SDK compile or native filesystem test."""
from pathlib import Path
import subprocess
import tempfile
import textwrap

root = Path(__file__).resolve().parents[1]
helper = root / 'app/src/main/java/app/lensdrop/cameraprobe/AndroidOutputDurability.java'
sources = {
    'android/system/ErrnoException.java': '''
        package android.system;
        public class ErrnoException extends Exception {
            public ErrnoException(String reason) { super(reason); }
        }
    ''',
    'android/system/OsConstants.java': '''
        package android.system;
        public final class OsConstants {
            public static final int O_RDONLY=0, O_CLOEXEC=1, O_NOFOLLOW=2, O_NONBLOCK=4;
            public static boolean S_ISDIR(int mode) { return mode==1; }
        }
    ''',
    'android/system/StructStat.java': '''
        package android.system;
        public final class StructStat {
            public final int st_mode;
            public StructStat(int mode) { st_mode=mode; }
        }
    ''',
    'android/system/Os.java': '''
        package android.system;
        import java.io.FileDescriptor;
        public final class Os {
            public static int stage, opens, stats, syncs, closes, flags;
            public static FileDescriptor descriptor;
            public static void reset(int failure) {
                stage=failure; opens=stats=syncs=closes=flags=0; descriptor=null;
            }
            public static FileDescriptor open(String path,int f,int mode) throws ErrnoException {
                opens++; flags=f;
                if(stage==1) throw new ErrnoException("open failed");
                return descriptor=new FileDescriptor();
            }
            public static StructStat fstat(FileDescriptor d) throws ErrnoException {
                if(d!=descriptor) throw new AssertionError("wrong descriptor");
                stats++; if(stage==2) throw new ErrnoException("fstat failed");
                return new StructStat(stage==3?0:1);
            }
            public static void fsync(FileDescriptor d) throws ErrnoException {
                if(d!=descriptor) throw new AssertionError("wrong descriptor");
                syncs++; if(stage==4) throw new ErrnoException("fsync failed");
            }
            public static void close(FileDescriptor d) throws ErrnoException {
                if(d!=descriptor) throw new AssertionError("wrong descriptor");
                closes++; if(stage==5) throw new ErrnoException("close failed");
            }
        }
    ''',
    'app/lensdrop/cameraprobe/DurabilityTest.java': '''
        package app.lensdrop.cameraprobe;
        import android.system.Os;
        import android.system.OsConstants;
        import java.io.*;
        public final class DurabilityTest {
            static int assertions;
            static void check(boolean ok,String label) {
                if(!ok) throw new AssertionError(label); assertions++;
            }
            public static void main(String[] args) throws Exception {
                for(int stage=0;stage<=5;stage++) {
                    Os.reset(stage); boolean failed=false;
                    try { AndroidOutputDurability.syncDirectory(new File("private")); }
                    catch(IOException e) { failed=true; check(e.getMessage().contains("do not release original"),"cleanup refused"); }
                    check(failed==(stage>=1&&stage<=4),"failure propagation "+stage);
                    check(Os.opens==1,"one open");
                    check(Os.flags==(OsConstants.O_RDONLY|OsConstants.O_CLOEXEC|OsConstants.O_NOFOLLOW|OsConstants.O_NONBLOCK),"public guarded flags");
                    check(Os.stats==(stage==1?0:1),"fstat");
                    check(Os.syncs==(stage==0||stage>=4?1:0),"fsync only after directory check");
                    check(Os.closes==(stage==1?0:1),"close descriptor");
                }
                System.out.println("PASS Android durability helper mock paths: "+assertions+" assertions (not native Android)");
            }
        }
    '''
}
with tempfile.TemporaryDirectory() as work:
    w=Path(work); paths=[]
    for n,body in sources.items():
        p=w/n; p.parent.mkdir(parents=True,exist_ok=True); p.write_text(textwrap.dedent(body),encoding='utf-8'); paths.append(str(p))
    subprocess.run(['javac','--release','17','-d',str(w/'classes'),str(helper),*paths],check=True)
    subprocess.run(['java','-cp',str(w/'classes'),'app.lensdrop.cameraprobe.DurabilityTest'],check=True)
