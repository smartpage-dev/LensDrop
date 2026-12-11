package app.lensdrop.transfer.usb;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.*;
import app.lensdrop.transfer.UsbUploadBridge;
/** Resolves only a registered automatic USB capture in the exact event scope. No arbitrary paths. */
public final class UsbDeliverySource {
 public static final String PREFIX="lensdrop-usb://capture/";
 public static boolean isUsb(String uri){return uri!=null&&uri.startsWith(PREFIX);}
 public static String id(String uri)throws IOException{if(!isUsb(uri))throw new IOException("Not USB source");String id=uri.substring(PREFIX.length());if(!id.matches("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}"))throw new IOException("Invalid USB capture");return id;}
 public static final class Asset {public final File file; public final String hash; public final long bytes;Asset(File f,String h,long b){file=f;hash=h;bytes=b;}}
 private static BetaCaptureStore store(Context c,String scope)throws IOException{return new BetaCaptureStore(new File(c.getFilesDir(),"lensdrop-usb-beta-v1"),scope,AndroidOutputDurability::syncDirectory,false);}
 private static BetaCaptureStore.Capture capture(BetaCaptureStore s,String uri)throws IOException{BetaCaptureStore.Capture c=s.readCapture(new File(s.records,id(uri)+".capture"));if(c.autoDelivery.isEmpty())throw new IOException("Not automatic delivery");return c;}
 public static Asset resolve(Context context,String scope,String uri,UsbUploadBridge.Guard guard)throws IOException{BetaCaptureStore s=store(context,scope);BetaCaptureStore.Capture c=capture(s,uri);BetaUploadStore.Asset a=new BetaUploadStore(s).asset(c,guard::check);return new Asset(a.file,a.hash,a.bytes);}
 public static Bitmap thumbnail(Context context,String scope,String uri,int edge)throws IOException{BetaCaptureStore s=store(context,scope);File f=s.original(capture(s,uri));BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeFile(f.getPath(),o);if(o.outWidth<=0||o.outHeight<=0||(long)o.outWidth*o.outHeight>100000000L)return null;o.inSampleSize=1;while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>edge&&o.inSampleSize<1073741824)o.inSampleSize*=2;o.inJustDecodeBounds=false;return BitmapFactory.decodeFile(f.getPath(),o);}
 private UsbDeliverySource(){}
}
