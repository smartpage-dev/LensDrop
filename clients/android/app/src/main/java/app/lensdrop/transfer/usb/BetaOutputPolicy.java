package app.lensdrop.transfer.usb;

import java.io.File;
import java.util.Objects;

/** Immutable snapshot; deliberately contains no release/delete operation. */
final class BetaOutputPolicy {
    enum Mode { ORIGINAL, BOTH, OPTIMIZED }
    interface EncoderFactory { OutputStore.Encoder encoder(File source); }
    final Mode mode;final OutputProfile delivery,print;
    BetaOutputPolicy(Mode mode,OutputProfile delivery,OutputProfile print){
        this.mode=Objects.requireNonNull(mode);this.delivery=delivery;this.print=print;
        if(mode==Mode.ORIGINAL){if(delivery!=null||print!=null)throw new IllegalArgumentException("Original mode has no derived profile");}
        else if(delivery==null||delivery.original()||!delivery.purpose.equals("delivery")||(print!=null&&(print.original()||!print.purpose.equals("print"))))throw new IllegalArgumentException("Automatic output requires non-original profiles");
    }
    String key(){return mode.name()+" "+(delivery==null?"-":delivery.key())+" "+(print==null?"-":print.key());}
    static String profile(OutputProfile p){return p==null?"-":p.edge+":"+p.quality+":"+p.targetKiB;}
    static OutputProfile parseProfile(String s,String purpose){if(s.equals("-"))return null;String[] x=s.split(":",-1);if(x.length!=3)throw new IllegalArgumentException("Invalid profile");return new OutputProfile(purpose,Integer.parseInt(x[0]),Integer.parseInt(x[1]),Integer.parseInt(x[2]));}
}
