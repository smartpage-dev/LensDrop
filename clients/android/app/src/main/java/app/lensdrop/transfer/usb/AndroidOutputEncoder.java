package app.lensdrop.transfer.usb;

import android.graphics.Bitmap;
import android.graphics.ColorSpace;
import android.graphics.ImageDecoder;
import java.io.*;

/** Android decoder applies EXIF orientation, requests sRGB and encodes from the primary image once. */
final class AndroidOutputEncoder implements OutputStore.Encoder {
    private final File source;
    AndroidOutputEncoder(File source){this.source=source;}
    @Override public int encode(File destination,OutputProfile profile,int w,int h,JpegStructure.Check guard)throws IOException{
        guard.check();Bitmap bitmap=null;try{
            bitmap=ImageDecoder.decodeBitmap(ImageDecoder.createSource(source),(decoder,info,src)->{decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB));decoder.setTargetSize(w,h);decoder.setOnPartialImageListener(e->false);});
            if(bitmap.getWidth()!=w||bitmap.getHeight()!=h||bitmap.getColorSpace()==null||!bitmap.getColorSpace().isSrgb())throw new IOException("Decoder output geometry/color space differs; no derivative saved");
            int used=profile.quality;for(int q:profile.attempts()){guard.check();try(FileOutputStream out=new FileOutputStream(destination,false)){if(!bitmap.compress(Bitmap.CompressFormat.JPEG,q,out))throw new IOException("JPEG encoder refused");out.getFD().sync();}used=q;if(profile.meets(destination.length()))break;}
            guard.check();JpegStructure.Report report=JpegStructure.scan(destination,guard);ImageValidation.verifyDecode(destination,report,w,h,guard);return used;
        }catch(OutOfMemoryError e){throw new IOException("Memory pressure; select a smaller long edge",e);}catch(RuntimeException e){throw new IOException("Android output decoder/encoder rejected image",e);}finally{if(bitmap!=null)bitmap.recycle();}
    }
}
