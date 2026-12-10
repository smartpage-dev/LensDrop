package app.lensdrop.transfer.usb;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
import java.io.*;
import java.nio.ByteBuffer;

/** Structural gate plus sampled Android decoder checks for primary and indexed preview.
 * Decode is read-only and is not proof of full entropy integrity or SD original equality. */
final class ImageValidation {
    static JpegStructure.Report verify(File f,int width,int height,JpegStructure.Check guard)throws IOException{
        JpegStructure.Report r=JpegStructure.scan(f,guard);verifyDecode(f,r,width,height,guard);return r;
    }
    static void verifyDecode(File f,JpegStructure.Report r,int width,int height,JpegStructure.Check guard)throws IOException{
        if(!r.accepted())throw new IOException(r.toString());
        if((width>0&&width!=r.width)||(height>0&&height!=r.height))throw new IOException("ObjectInfo/SOF dimensions differ");
        Bitmap bitmap=decode(ImageDecoder.createSource(f),r.width,r.height,8,1536,guard);bitmap.recycle();
        if(r.multi!=null){MpfIndex.Result m=r.multi;bitmap=decode(ImageDecoder.createSource(ByteBuffer.wrap(MpfIndex.previewBytes(f,m))),m.width,m.height,4,768,guard);bitmap.recycle();}
        guard.check();
    }
    private static Bitmap decode(ImageDecoder.Source source,int width,int height,int minSample,int target,JpegStructure.Check guard)throws IOException{
        if(width<1||height<1||(long)width*height>100_000_000L)throw new IOException("Image pixel cap exceeded");
        guard.check();Bitmap bitmap=null;boolean ok=false;
        try {bitmap=ImageDecoder.decodeBitmap(source,(decoder,info,src)->{
            int w=info.getSize().getWidth(),h=info.getSize().getHeight();
            if(!((w==width&&h==height)||(w==height&&h==width)))throw new IllegalArgumentException("Decoder/SOF dimensions differ");
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);int sample=minSample;while((Math.max(w,h)+sample-1)/sample>target)sample*=2;decoder.setTargetSampleSize(sample);decoder.setOnPartialImageListener(error->false);
        });if(bitmap.getWidth()<1||bitmap.getHeight()<1||Math.max(bitmap.getWidth(),bitmap.getHeight())>target+8)throw new IOException("Decode output outside size cap");guard.check();ok=true;return bitmap;}
        catch(RuntimeException e){throw new IOException("Decoder rejected JPEG",e);}finally{if(!ok&&bitmap!=null)bitmap.recycle();}
    }
    static final class Preview{final Bitmap bitmap;final String description;Preview(Bitmap b,String d){bitmap=b;description=d;}}
    static Preview preview(File f,JpegStructure.Report r,JpegStructure.Check guard)throws IOException{
        if(!r.accepted())throw new IOException("Candidate no longer structurally valid");
        MpfIndex.Result m=r.multi;
        // Use a thumbnail only when its raw aspect agrees and the primary orientation is known.
        // If the thumbnail declares an orientation, let ImageDecoder honor it. Otherwise inherit
        // the primary's orientation only in the observed S9-style same-aspect case.
        if(m!=null&&(long)m.width*r.height==(long)m.height*r.width&&r.orientation>=1&&r.orientation<=8&&(m.orientation==0||m.orientation==r.orientation)){
            Bitmap b=decode(ImageDecoder.createSource(ByteBuffer.wrap(MpfIndex.previewBytes(f,m))),m.width,m.height,2,768,guard);
            boolean keep=false;
            try{if(m.orientation==0&&r.orientation!=1){Bitmap turned=orient(b,r.orientation);if(turned!=b){b.recycle();b=turned;}}guard.check();keep=true;return new Preview(b,"Indexed MPF preview · display only / 內嵌預覽");}finally{if(!keep)b.recycle();}
        }
        return new Preview(decode(ImageDecoder.createSource(f),r.width,r.height,8,768,guard),"Sampled primary image · display only / 主相片預覽");
    }
    private static Bitmap orient(Bitmap b,int o){
        float[] a;switch(o){case 2:a=new float[]{-1,0,0,0,1,0,0,0,1};break;case 3:a=new float[]{-1,0,0,0,-1,0,0,0,1};break;case 4:a=new float[]{1,0,0,0,-1,0,0,0,1};break;case 5:a=new float[]{0,1,0,1,0,0,0,0,1};break;case 6:a=new float[]{0,-1,0,1,0,0,0,0,1};break;case 7:a=new float[]{0,-1,0,-1,0,0,0,0,1};break;case 8:a=new float[]{0,1,0,-1,0,0,0,0,1};break;default:return b;}
        Matrix m=new Matrix();m.setValues(a);return Bitmap.createBitmap(b,0,0,b.getWidth(),b.getHeight(),m,true);
    }
}
