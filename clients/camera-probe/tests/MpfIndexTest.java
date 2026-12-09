package app.lensdrop.cameraprobe;

import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;

/** Synthetic MPF regression, plus optional private S9 originals supplied only at local test time. */
public final class MpfIndexTest {
    static int checks;
    static void ok(boolean yes,String why){if(!yes)throw new AssertionError(why);checks++;}
    static byte[] jpeg(int w,int h)throws IOException{BufferedImage image=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);for(int y=0;y<h;y++)for(int x=0;x<w;x++)image.setRGB(x,y,((x*7&255)<<16)|((y*5&255)<<8)|(x^y)&255);ByteArrayOutputStream out=new ByteArrayOutputStream();if(!ImageIO.write(image,"JPEG",out))throw new IOException("JPEG writer absent");return out.toByteArray();}
    static byte[] app(int marker,byte[] data)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();DataOutputStream d=new DataOutputStream(out);d.writeShort(0xff00|marker);d.writeShort(data.length+2);d.write(data);return out.toByteArray();}
    static byte[] join(byte[]... xs)throws IOException{ByteArrayOutputStream o=new ByteArrayOutputStream();for(byte[] x:xs)o.write(x);return o.toByteArray();}
    static byte[] exif(int orientation,ByteOrder order)throws IOException{ByteBuffer b=ByteBuffer.allocate(26).order(order);b.putShort((short)(order==ByteOrder.LITTLE_ENDIAN?0x4949:0x4d4d)).putShort((short)42).putInt(8).putShort((short)1).putShort((short)0x0112).putShort((short)3).putInt(1).putShort((short)orientation).putShort((short)0).putInt(0);return app(0xe1,join(new byte[]{'E','x','i','f',0,0},b.array()));}
    static int align(int n){return (n+511)&~511;}
    static final class Fixture{final byte[] bytes;final int tiff,table,primaryEnd,previewStart,previewLength;final ByteOrder order;Fixture(byte[] b,int t,int p,int start,int len,ByteOrder o){bytes=b;tiff=t;table=t+50;primaryEnd=p;previewStart=start;previewLength=len;order=o;}}
    static Fixture make(ByteOrder order,boolean pad,int orientation)throws IOException{
        byte[] primary=jpeg(192,128),preview=jpeg(96,64),exif=exif(orientation,order);
        int tiff=2+exif.length+8; // SOI, EXIF segment, APP2 marker/length, MPF signature.
        int pEnd=primary.length+exif.length+8+82, start=pad?align(pEnd):pEnd, end=start+preview.length, size=pad?align(end):end;
        ByteBuffer t=ByteBuffer.allocate(82).order(order);t.putShort((short)(order==ByteOrder.LITTLE_ENDIAN?0x4949:0x4d4d)).putShort((short)42).putInt(8).putShort((short)3);
        t.putShort((short)0xb000).putShort((short)7).putInt(4).put(new byte[]{'0','1','0','0'});
        t.putShort((short)0xb001).putShort((short)4).putInt(1).putInt(2);
        t.putShort((short)0xb002).putShort((short)7).putInt(32).putInt(50).putInt(0);
        t.putInt(0x80030000).putInt(pEnd).putInt(0).putShort((short)2).putShort((short)0);
        t.putInt(0x40010002).putInt(preview.length).putInt(start-tiff).putShort((short)0).putShort((short)0);
        byte[] first=join(Arrays.copyOfRange(primary,0,2),exif,app(0xe2,join(new byte[]{'M','P','F',0},t.array())),Arrays.copyOfRange(primary,2,primary.length));
        ok(first.length==pEnd,"synthetic primary length");byte[] out=Arrays.copyOf(first,size);Arrays.fill(out,pEnd,start,(byte)0x33);System.arraycopy(preview,0,out,start,preview.length);Arrays.fill(out,end,size,(byte)0x39);
        return new Fixture(out,tiff,pEnd,start,preview.length,order);
    }
    static byte[] set(Fixture f,int offset,int value){byte[] x=f.bytes.clone();ByteBuffer.wrap(x).order(f.order).putInt(offset,value);return x;}
    static JpegStructure.Report test(File path,byte[] bytes,JpegStructure.Verdict verdict,String name)throws IOException{Files.write(path.toPath(),bytes);JpegStructure.Report r=JpegStructure.scan(path);ok(r.verdict==verdict,name+": "+r);ok(Arrays.equals(bytes,Files.readAllBytes(path.toPath())),name+" source untouched");return r;}
    static void reject(File p,byte[] b,String label)throws IOException{Files.write(p.toPath(),b);JpegStructure.Report r=JpegStructure.scan(p);ok(!r.accepted(),label+" accepted: "+r);try{CopyVerifier.hash(p,p.length());throw new AssertionError(label+" accepted by copy gate");}catch(IOException expected){checks++;}}
    static void decode(File f,JpegStructure.Report r)throws IOException{BufferedImage first=ImageIO.read(f);ok(first!=null&&first.getWidth()==r.width&&first.getHeight()==r.height,"primary desktop decoder");BufferedImage second=ImageIO.read(new ByteArrayInputStream(MpfIndex.previewBytes(f,r.multi)));ok(second!=null&&second.getWidth()==r.multi.width&&second.getHeight()==r.multi.height,"preview desktop decoder");}
    public static void main(String[] args)throws Exception{
        Path dir=Files.createTempDirectory("probe-mpf-test");File f=dir.resolve("test.jpg").toFile();try{
            for(ByteOrder order:new ByteOrder[]{ByteOrder.LITTLE_ENDIAN,ByteOrder.BIG_ENDIAN})for(boolean aligned:new boolean[]{false,true})for(int orientation:new int[]{1,2,3,4,5,6,7,8}){
                Fixture v=make(order,aligned,orientation);JpegStructure.Report r=test(f,v.bytes,JpegStructure.Verdict.COMPLETE_MPF,"valid "+order+" aligned="+aligned);
                ok(r.orientation==orientation,"primary orientation");ok(r.multi.offset==v.previewStart&&r.multi.length==v.previewLength&&r.multi.gap==v.previewStart-v.primaryEnd&&r.multi.tail==v.bytes.length-v.previewStart-v.previewLength,"indexed bounds");ok(r.multi.width==96&&r.multi.height==64,"preview dims");ok(r.multi.orientation==0,"unknown preview orientation");ok(ExifOrientation.swapsAxes(orientation)==(orientation>=5),"orientation axes");decode(f,r);
                String hash=CopyVerifier.rawHash(f,f.length());ok(CopyVerifier.hash(f,f.length()).equals(hash),"full byte hash");File stored=CopyVerifier.commit(f,dir.toFile(),v.bytes.length);ok(Arrays.equals(Files.readAllBytes(stored.toPath()),v.bytes),"commit exact bytes");Files.delete(stored.toPath());
            }
            Fixture v=make(ByteOrder.LITTLE_ENDIAN,true,6);int t=v.table;
            reject(f,set(v,v.tiff+4,0x7fffffff),"IFD offset outside APP2");
            reject(f,set(v,v.tiff+4,9),"misaligned IFD");
            reject(f,set(v,v.tiff+30,3),"wrong image count");
            reject(f,set(v,v.tiff+38,16),"wrong MPEntry length");
            reject(f,set(v,v.tiff+42,0xfffffff0),"MPEntry offset overflow");
            reject(f,set(v,v.tiff+42,8),"MPEntry overlap IFD");
            reject(f,set(v,t+4,v.primaryEnd-1),"wrong primary length");
            reject(f,set(v,t+8,1),"nonzero first offset");
            reject(f,set(v,t+16,0x40020001),"unsupported image type");
            reject(f,set(v,t+16,0x41010002),"non-JPEG format");
            reject(f,set(v,t+20,0x7fffffff),"preview size cap");
            reject(f,set(v,t+24,1),"preview overlap primary");
            reject(f,set(v,t+24,0xfffffff0),"preview offset overflow");
            reject(f,set(v,t+24,v.previewStart-v.tiff+1),"wrong preview offset");
            reject(f,set(v,t+20,v.previewLength-2),"truncated indexed length");
            reject(f,set(v,t+20,v.previewLength+2),"extra bytes within declared preview");
            byte[] dep=v.bytes.clone();dep[t+12]=1;reject(f,dep,"self dependency");
            byte[] broken=v.bytes.clone();broken[v.previewStart+v.previewLength-1]=0;reject(f,broken,"preview missing EOI");
            byte[] fake=v.bytes.clone();fake[v.previewStart]=0;reject(f,fake,"preview missing SOI");
            reject(f,Arrays.copyOf(v.bytes,v.previewStart+v.previewLength-5),"truncated transfer");
            reject(f,Arrays.copyOf(v.bytes,v.primaryEnd),"primary only despite MPF index");
            reject(f,Arrays.copyOf(v.bytes,v.bytes.length+1),"unrecognized trailer");
            reject(f,Arrays.copyOf(v.bytes,v.bytes.length+512),"overlong aligned trailer");
            byte[] duplicate=v.bytes.clone();duplicate[v.tiff+34]=1;duplicate[v.tiff+35]=(byte)0xb0;reject(f,duplicate,"duplicate NumberOfImages");
            // Real photos are optional local input, never distributed or required in GitHub CI.
            for(String arg:args){File input=new File(arg);JpegStructure.Report r=JpegStructure.scan(input);ok(r.verdict==JpegStructure.Verdict.COMPLETE_MPF,"private camera reference "+r);decode(input,r);String hash=CopyVerifier.rawHash(input,input.length());Files.copy(input.toPath(),f.toPath(),StandardCopyOption.REPLACE_EXISTING);File stored=CopyVerifier.commit(f,dir.toFile(),input.length());ok(Files.mismatch(input.toPath(),stored.toPath())==-1,"private camera reference exact commit");ok(CopyVerifier.rawHash(stored,stored.length()).equals(hash),"private camera reference unchanged hash");System.out.println("PRIVATE reference: "+input.getName()+" SHA256="+hash+" "+r);Files.delete(stored.toPath());}
            System.out.println("PASS MPF regression: "+checks+" assertions");
        }finally{try(java.util.stream.Stream<Path> all=Files.walk(dir)){for(Path p:(Iterable<Path>)all.sorted(Comparator.reverseOrder())::iterator)Files.deleteIfExists(p);}}
    }
}
