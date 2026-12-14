package app.lensdrop.transfer.usb;
import android.content.Context;
import android.graphics.Bitmap;
import java.io.*;
import app.lensdrop.transfer.MediaWorkGuard;
/** Resolves only a registered automatic USB capture in the exact event scope. No arbitrary paths. */
public final class UsbDeliverySource {
 public static final String PREFIX="lensdrop-usb://capture/";
 public static boolean isUsb(String uri){return uri!=null&&uri.startsWith(PREFIX);}
 public static String id(String uri)throws IOException{if(!isUsb(uri))throw new IOException("Not USB source");String id=uri.substring(PREFIX.length());if(!id.matches("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}"))throw new IOException("Invalid USB capture");return id;}
 public static final class Asset {public final File file; public final String hash; public final long bytes;Asset(File f,String h,long b){file=f;hash=h;bytes=b;}}
 private static BetaCaptureStore store(Context c,String scope)throws IOException{return new BetaCaptureStore(new File(c.getFilesDir(),"lensdrop-usb-beta-v1"),scope,AndroidOutputDurability::syncDirectory,false);}
 private static BetaCaptureStore.Capture capture(BetaCaptureStore s,String uri)throws IOException{BetaCaptureStore.Capture c=s.readCapture(new File(s.records,id(uri)+".capture"));if(c.autoDelivery.isEmpty())throw new IOException("Not automatic delivery");return c;}
 public static Asset resolve(Context context,String scope,String uri,MediaWorkGuard guard)throws IOException{BetaCaptureStore s=store(context,scope);BetaCaptureStore.Capture c=capture(s,uri);BetaUploadStore.Asset a=new BetaUploadStore(s).asset(c,guard::check);return new Asset(a.file,a.hash,a.bytes);}
 public static Bitmap thumbnail(Context context,String scope,String uri,int edge)throws IOException{BetaCaptureStore s=store(context,scope);File f=s.original(capture(s,uri));if(!f.isFile()||java.nio.file.Files.isSymbolicLink(f.toPath()))throw new IOException("Local master unavailable");return UsbLocalGallerySection.decode(f,edge);}
 /** Ticket art must use the validated immutable original, not an upload variant or cloud fallback. */
 public static Bitmap ticketThumbnail(Context context,String scope,String uri,int edge)throws IOException{
  if(edge<1||edge>256)throw new IOException("Ticket thumbnail bounds");
  return verifiedTicketAsset(context,scope,uri).decode(edge);
 }
 public static final class TicketAsset {
  private final File file;public final String hash;private final long bytes;
  private TicketAsset(File f,String h,long n){file=f;hash=h;bytes=n;}
  public Bitmap decode(int edge)throws IOException{
   if(edge<1||edge>256||!file.isFile()||java.nio.file.Files.isSymbolicLink(file.toPath())||file.length()!=bytes)throw new IOException("Ticket thumbnail bounds or source changed");
   return UsbLocalGallerySection.decode(file,edge);
  }
 }
 public static TicketAsset verifiedTicketAsset(Context context,String scope,String uri)throws IOException{
  BetaCaptureStore s=store(context,scope);BetaCaptureStore.Capture c=capture(s,uri);File f=s.original(c);
  if(!f.isFile()||java.nio.file.Files.isSymbolicLink(f.toPath())||!CopyVerifier.rawHash(f,c.bytes).equals(c.hash))throw new IOException("Ticket source unavailable or changed");
  return new TicketAsset(f,c.hash,c.bytes);
 }
 private UsbDeliverySource(){}
}
