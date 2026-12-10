package app.lensdrop.transfer.usb;

import java.io.*;
import java.util.Locale;

/** Narrow baseline MPF JPEG policy, not a general MPO parser. Accept a primary and one indexed large
 * thumbnail; permit only exact 512-byte boundary fill (or no gap), as observed on DC-S9 FW2.1.
 * Gap/trailer contents are preserved but NOT authenticated or interpreted by this parser.
 * The complete received file is always hashed and committed unchanged. */
final class MpfIndex {
    static final long MAX_PREVIEW=4L*1024*1024,MAX_PREVIEW_PIXELS=16_000_000L;
    static final class Invalid extends IOException { Invalid(String why){super(why);} }
    static final class Result {
        final long offset,length,gap,tail;final int width,height,orientation,type;
        Result(long offset,long length,long gap,long tail,JpegStructure.Report thumb,int orientation,int type){this.offset=offset;this.length=length;this.gap=gap;this.tail=tail;width=thumb.width;height=thumb.height;this.orientation=orientation;this.type=type;}
        String describe(){return String.format(Locale.ROOT,"baseline MPF 2 JPEGs; preview offset=%d length=%d %dx%d type=%06x orientation=%d; interImage=%d finalTrailer=%d (unchanged, not interpreted)",offset,length,width,height,type,orientation,gap,tail);}
    }
    private static void require(boolean ok,String why)throws Invalid{if(!ok)throw new Invalid(why);}
    private static boolean gapAllowed(long start,long end){return end==start||(end>start&&end-start<=511&&end%512==0);}
    static Result read(File f,JpegStructure.Report primary,JpegStructure.Check guard)throws IOException{
        try{return parse(f,primary,guard);}catch(TiffFields.Invalid e){throw new Invalid(e.getMessage());}
    }
    private static Result parse(File f,JpegStructure.Report primary,JpegStructure.Check guard)throws IOException{
        require(primary.mpfCount==1,"expected exactly one primary MPF APP2");
        require(primary.mpfOffset>=0&&primary.mpfOffset+primary.mpfLength<=primary.end,"MPF APP2 outside primary");
        guard.check();TiffFields t=new TiffFields(TiffFields.segment(f,primary.mpfOffset,primary.mpfLength,4));
        long ifd=t.ifd(),table=-1,images=-1;int count=t.count(ifd);boolean version=false;long tableEnd=ifd+2L+12L*count+4;
        for(int i=0;i<count;i++){
            long p=ifd+2L+12L*i;int tag=t.u16(p),type=t.u16(p+2);long n=t.u32(p+4);
            if(tag==0xb000){require(!version&&type==7&&n==4,"invalid/duplicate MPFVersion");int v=(int)p+8;require(t.data[v]=='0'&&t.data[v+1]=='1'&&t.data[v+2]=='0'&&t.data[v+3]=='0',"unsupported MPF version");version=true;}
            else if(tag==0xb001){require(images<0&&type==4&&n==1,"invalid/duplicate NumberOfImages");images=t.u32(p+8);}
            else if(tag==0xb002){require(table<0&&type==7&&n==32,"MPEntry must describe exactly two images");table=t.u32(p+8);}
        }
        require(version&&images==2&&table>=tableEnd&&(table&1)==0,"missing or unsupported MP index");t.range(table,32);
        // The first image uses a null offset. Subsequent offsets are relative to MP endian, not APP2/SOI.
        long a0=t.u32(table),n0=t.u32(table+4),o0=t.u32(table+8);
        long a1=t.u32(table+16),n1=t.u32(table+20),o1=t.u32(table+24);
        require((a0&0x1f000000L)==0&&(a1&0x1f000000L)==0,"unsupported MP data format/reserved bits");
        require((a0&0xffffff)==0x030000,"not a baseline MP primary");int kind=(int)(a1&0xffffff);
        require(kind==0x010001||kind==0x010002,"only indexed large thumbnail supported");
        for(int i=0;i<2;i++)for(int j=0;j<2;j++){int dep=t.u16(table+16L*i+12+2L*j);require(dep==0||(dep>=1&&dep<=2&&dep!=i+1),"invalid dependency entry");}
        require(o0==0&&n0==primary.end,"primary MP size/offset disagrees with marker scan");
        require(o1>0&&n1>=4&&n1<=MAX_PREVIEW,"preview offset/size cap");long start=primary.mpfOffset+4+o1;
        require(start>=primary.end&&start<=primary.size&&n1<=primary.size-start,"preview overlaps or exceeds file");long end=start+n1;
        require(gapAllowed(primary.end,start)&&gapAllowed(end,primary.size),"unrecognized inter-image/trailing layout");
        JpegStructure.Report thumb=JpegStructure.scanRange(f,start,n1,guard,false);
        require(thumb.verdict==JpegStructure.Verdict.COMPLETE&&thumb.end==n1&&!thumb.mpf,"indexed preview JPEG incomplete, nested MPF, or declared size wrong");
        require((long)thumb.width*thumb.height<=MAX_PREVIEW_PIXELS&&thumb.width<=primary.width&&thumb.height<=primary.height,"preview dimensions outside policy");
        int orientation=ExifOrientation.read(f,thumb.exifOffset,thumb.exifLength);
        guard.check();return new Result(start,n1,start-primary.end,primary.size-end,thumb,orientation,kind);
    }
    static byte[] previewBytes(File f,Result r)throws IOException{
        if(r.length<4||r.length>MAX_PREVIEW||r.offset<0||r.offset>f.length()||r.length>f.length()-r.offset)throw new IOException("Preview range changed");
        byte[] bytes=new byte[(int)r.length];try(RandomAccessFile in=new RandomAccessFile(f,"r")){in.seek(r.offset);in.readFully(bytes);}return bytes;
    }
}
