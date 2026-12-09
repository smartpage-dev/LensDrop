package app.lensdrop.cameraprobe;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import java.io.*;

/** Structural check plus sampled decoder pass; never changes bytes. Not proof of SD equality. */
final class ImageValidation {
    static JpegStructure.Report verify(File f,int width,int height,JpegStructure.Check guard)throws IOException{
        JpegStructure.Report r=JpegStructure.scan(f,guard);verifyDecode(f,r,width,height,guard);return r;
    }
    static void verifyDecode(File f,JpegStructure.Report r,int width,int height,JpegStructure.Check guard)throws IOException{
        if(r.verdict!=JpegStructure.Verdict.COMPLETE)throw new IOException(r.toString());
        if((width>0&&width!=r.width)||(height>0&&height!=r.height))throw new IOException("ObjectInfo/SOF dimensions differ");
        if((long)r.width*r.height>100_000_000L)throw new IOException("Image pixel cap exceeded");
        guard.check();Bitmap bitmap=null;
        try {bitmap=ImageDecoder.decodeBitmap(ImageDecoder.createSource(f),(decoder,info,src)->{
            int w=info.getSize().getWidth(),h=info.getSize().getHeight();
            if(w<=0||h<=0||(long)w*h>100_000_000L)throw new IllegalArgumentException("decode dimension cap");
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);decoder.setTargetSampleSize(Math.max(8,(Math.max(w,h)+1535)/1536));decoder.setOnPartialImageListener(error->false);
        });if(bitmap.getWidth()<1||bitmap.getHeight()<1)throw new IOException("Empty decode");}
        catch(RuntimeException e){throw new IOException("Decoder rejected JPEG",e);}finally{if(bitmap!=null)bitmap.recycle();}
        guard.check();
    }
}
