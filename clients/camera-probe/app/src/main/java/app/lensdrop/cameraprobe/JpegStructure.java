package app.lensdrop.cameraprobe;
import java.io.*;
import java.util.Locale;

/** Bounded primary JPEG marker scan. APP/COM data is skipped, never searched for EOI.
 * Not an entropy decoder or an EXIF/MPF validator. Unknown trailers remain diagnostic. */
final class JpegStructure {
    enum Verdict { COMPLETE, COMPLETE_TRAILING_ZERO, COMPLETE_TRAILING_FF, COMPLETE_TRAILING_JPEG, COMPLETE_TRAILING_UNKNOWN, TRUNCATED, MALFORMED }
    static final class Report {
        Verdict verdict; String detail=""; long size,end=-1,trailing; int width,height,scans,segments; boolean exif,mpf;
        @Override public String toString(){return String.format(Locale.ROOT,"%s: %s; bytes=%d primaryEnd=%d trailing=%d SOF=%dx%d scans=%d segments=%d EXIF=%b MPF=%b",verdict,detail,size,end,trailing,width,height,scans,segments,exif,mpf);}
    }
    interface Check {void check() throws IOException;}
    private static final class Input implements Closeable {
        final InputStream in; final Check guard; long pos; Input(File f,Check g)throws IOException{in=new BufferedInputStream(new FileInputStream(f),65536);guard=g;}
        int read()throws IOException{if((pos&65535)==0)guard.check();int b=in.read();if(b<0)throw new EOFException();pos++;return b;}
        int u16()throws IOException{return (read()<<8)|read();}
        void skip(int n)throws IOException{while(n-->0)read();}
        public void close()throws IOException{in.close();}
    }
    private static Report end(Report r,Verdict v,String d){r.verdict=v;r.detail=d;return r;}
    static Report scan(File f)throws IOException{return scan(f,()->{});}
    static Report scan(File f,Check guard)throws IOException {
        Report r=new Report();r.size=f.length();if(r.size<4||r.size>CopyVerifier.LIMIT)return end(r,Verdict.MALFORMED,"outside size cap");
        try(Input in=new Input(f,guard)){
            if(in.u16()!=0xffd8)return end(r,Verdict.MALFORMED,"no SOI");
            int marker=-1,components=0,restart=0;boolean frame=false;
            while(true){
                if(marker<0){if(in.read()!=255)return end(r,Verdict.MALFORMED,"expected marker");do{marker=in.read();}while(marker==255);}
                int m=marker;marker=-1;if(m==0xd9){if(!frame||r.scans==0)return end(r,Verdict.MALFORMED,"EOI before frame/scan");r.end=in.pos;break;}
                if(m==0||m==0xd8||(m>=0xd0&&m<=0xd7))return end(r,Verdict.MALFORMED,"unexpected marker");
                if(++r.segments>4096)return end(r,Verdict.MALFORMED,"segment cap");if(m==1)continue;
                int n=in.u16()-2;if(n<0)return end(r,Verdict.MALFORMED,"bad segment length");if(in.pos+n>r.size)return end(r,Verdict.TRUNCATED,"segment exceeds file");
                boolean sof=m>=0xc0&&m<=0xcf&&m!=0xc4&&m!=0xc8&&m!=0xcc;
                if(sof){if(frame||n<6)return end(r,Verdict.MALFORMED,"invalid SOF");int precision=in.read();r.height=in.u16();r.width=in.u16();components=in.read();if(precision!=8||r.width==0||r.height==0||components<1||components>4||n!=6+3*components)return end(r,Verdict.MALFORMED,"unsupported frame");in.skip(n-6);frame=true;}
                else if(m==0xdb){int left=n;while(left>0){int spec=in.read();left--;int p=spec>>>4;if(p>1||(spec&15)>3)return end(r,Verdict.MALFORMED,"invalid DQT spec");int len=64*(p+1);if(left<len)return end(r,Verdict.MALFORMED,"invalid DQT length");in.skip(len);left-=len;}}
                else if(m==0xdd){if(n!=2)return end(r,Verdict.MALFORMED,"invalid DRI");restart=in.u16();}
                else if(m==0xda){if(!frame||n<6||++r.scans>256)return end(r,Verdict.MALFORMED,"invalid SOS");int count=in.read();if(count<1||count>components||n!=4+2*count)return end(r,Verdict.MALFORMED,"invalid scan components");in.skip(n-1);int rst=0;while(true){if(in.read()!=255)continue;int y;do{y=in.read();}while(y==255);if(y==0)continue;if(y>=0xd0&&y<=0xd7){if(restart==0||y-0xd0!=rst)return end(r,Verdict.MALFORMED,"invalid restart marker");rst=(rst+1)&7;continue;}marker=y;break;}}
                else if((m==0xe1||m==0xe2)&&n>=4){int a=in.read(),b=in.read(),c=in.read(),d=in.read();if(m==0xe1&&a=='E'&&b=='x'&&c=='i'&&d=='f')r.exif=true;if(m==0xe2&&a=='M'&&b=='P'&&c=='F'&&d==0)r.mpf=true;in.skip(n-4);}
                else in.skip(n);
            }
            r.trailing=r.size-r.end;if(r.trailing==0)return end(r,Verdict.COMPLETE,"primary EOI at EOF");
            boolean zero=true,ff=true;int first=-1,second=-1;for(long i=0;i<r.trailing;i++){int b=in.read();if(i==0)first=b;if(i==1)second=b;zero&=b==0;ff&=b==255;}
            if(first==255&&second==216)return end(r,Verdict.COMPLETE_TRAILING_JPEG,"additional SOI; MPF not validated");
            return end(r,zero?Verdict.COMPLETE_TRAILING_ZERO:ff?Verdict.COMPLETE_TRAILING_FF:Verdict.COMPLETE_TRAILING_UNKNOWN,"bytes after primary EOI; not accepted");
        }catch(EOFException e){return end(r,Verdict.TRUNCATED,"unexpected EOF before declared end");}
    }
}
