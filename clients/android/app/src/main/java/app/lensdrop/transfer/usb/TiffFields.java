package app.lensdrop.transfer.usb;

import java.io.*;

/** Reads a single bounded TIFF header/IFD. No recursive metadata traversal. */
final class TiffFields {
    static final class Invalid extends IOException { Invalid(String why){super(why);} }
    final byte[] data; final boolean little;
    TiffFields(byte[] data)throws Invalid{
        this.data=data;range(0,8);
        little=data[0]=='I'&&data[1]=='I';
        if(!little&&!(data[0]=='M'&&data[1]=='M'))throw new Invalid("TIFF byte order");
        if(u16(2)!=42)throw new Invalid("TIFF magic");
    }
    void range(long p,long n)throws Invalid{if(p<0||n<0||p>data.length||n>data.length-p)throw new Invalid("TIFF field outside APP segment");}
    int u16(long p)throws Invalid{range(p,2);int i=(int)p,a=data[i]&255,b=data[i+1]&255;return little?a|(b<<8):(a<<8)|b;}
    long u32(long p)throws Invalid{range(p,4);return little?(long)u16(p)|(long)u16(p+2)<<16:(long)u16(p)<<16|u16(p+2);}
    long ifd()throws Invalid{long offset=u32(4);if(offset<8||(offset&1)!=0)throw new Invalid("TIFF IFD offset");count(offset);return offset;}
    int count(long ifd)throws Invalid{int n=u16(ifd);if(n>256)throw new Invalid("TIFF IFD entry cap");range(ifd,2L+12L*n+4);return n;}
    static byte[] segment(File f,long start,int length,int prefix)throws IOException{
        if(start<0||length<prefix||length>65533||start>f.length()||length>f.length()-start)throw new Invalid("Invalid APP segment range");
        byte[] bytes=new byte[length-prefix];try(RandomAccessFile in=new RandomAccessFile(f,"r")){in.seek(start+prefix);in.readFully(bytes);}return bytes;
    }
}
