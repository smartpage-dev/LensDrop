package app.lensdrop.transfer.usb;
import java.io.*;

/** Only reads IFD0 orientation. Unknown or malformed EXIF yields 0; no EXIF writes. */
final class ExifOrientation {
    static int read(File f,long start,int length)throws IOException{
        if(start<0||length<14)return 0;
        try{
            try(RandomAccessFile in=new RandomAccessFile(f,"r")){in.seek(start+4);if(in.readUnsignedShort()!=0)return 0;}
            TiffFields t=new TiffFields(TiffFields.segment(f,start,length,6));long ifd=t.ifd();int count=t.count(ifd),result=0;
            for(int i=0;i<count;i++){long p=ifd+2L+12L*i;if(t.u16(p)!=0x0112)continue;
                if(result!=0||t.u16(p+2)!=3||t.u32(p+4)!=1)return 0;
                int v=t.u16(p+8);if(v<1||v>8)return 0;result=v;}
            return result;
        }catch(TiffFields.Invalid e){return 0;}
    }
    static boolean swapsAxes(int orientation){return orientation>=5&&orientation<=8;}
}
