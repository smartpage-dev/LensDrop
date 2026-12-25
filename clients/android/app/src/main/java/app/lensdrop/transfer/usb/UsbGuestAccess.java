package app.lensdrop.transfer.usb;

import android.content.Context;
import android.graphics.Bitmap;
import java.io.*;
import java.util.*;

/** Read-only bridge: USB capture identity is never a legacy queue job identity. */
public final class UsbGuestAccess {
    private UsbGuestAccess(){}
    public static final class Photo {
        public final String id,name,cloudId;public final boolean uploaded,hasPrint;
        Photo(BetaCaptureStore.Capture c,BetaUploadStore.Job j){id=c.id;name=c.name;uploaded=j.state==BetaUploadStore.State.UPLOADED;cloudId=uploaded?j.photo:"";hasPrint=c.policy.print!=null;}
    }
    private static BetaCaptureStore store(Context c,String scope)throws IOException{return new BetaCaptureStore(new File(c.getFilesDir(),"lensdrop-usb-beta-v1"),scope,AndroidOutputDurability::syncDirectory,false);}
    private static BetaCaptureStore.Capture capture(BetaCaptureStore s,String id)throws IOException {if(!UUID.fromString(id).toString().equals(id))throw new IOException("Invalid capture identity");return s.readCapture(new File(s.records,id+".capture"));}
    public static List<Photo> list(Context context,String scope)throws IOException {
        File global=new File(context.getFilesDir(),"lensdrop-usb-beta-v1");if(!new File(global,BetaCaptureStore.key(scope)).exists())return Collections.emptyList();
        BetaCaptureStore s=store(context,scope);BetaUploadStore uploads=new BetaUploadStore(s);List<Photo> out=new ArrayList<>();for(BetaCaptureStore.Capture c:s.list())out.add(new Photo(c,uploads.read(c)));Collections.reverse(out);return out;
    }
    public static Bitmap preview(Context context,String scope,String id,int edge)throws IOException {BetaCaptureStore s=store(context,scope);BetaCaptureStore.Capture c=capture(s,id);File f=s.original(c);if(!CopyVerifier.rawHash(f,c.bytes).equals(c.hash))throw new IOException("Original not verified");return UsbLocalGallerySection.decode(f,edge);}
    public static final class PrintAsset {public final File file;public final String hash;public final long bytes;PrintAsset(File f,String h,long b){file=f;hash=h;bytes=b;}}
    public static PrintAsset printAsset(Context context,String scope,String id,boolean variant)throws IOException {
        BetaCaptureStore s=store(context,scope);BetaCaptureStore.Capture c=capture(s,id);
        if(variant){OutputStore.Result r=s.variant(c,c.policy.print,()->{});return new PrintAsset(r.file,r.hash,r.bytes);}
        File f=s.original(c);if(!CopyVerifier.rawHash(f,c.bytes).equals(c.hash))throw new IOException("Original not verified");return new PrintAsset(f,c.hash,c.bytes);
    }
}
