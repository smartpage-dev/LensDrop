package app.lensdrop.transfer;
import java.io.*;
import java.util.*;
import java.nio.charset.StandardCharsets;

final class TicketWirePacingTest {
    static int assertions;
    static void yes(boolean b){assertions++;if(!b)throw new AssertionError("assertion "+assertions);}
    static byte[] bytes(int... a){byte[] b=new byte[a.length];for(int i=0;i<a.length;i++)b[i]=(byte)a[i];return b;}
    static byte[] join(byte[]... a)throws Exception{ByteArrayOutputStream b=new ByteArrayOutputStream();for(byte[] p:a)b.write(p);return b.toByteArray();}
    static byte[] ascii(String s){return s.getBytes(StandardCharsets.US_ASCII);}
    static byte[] qr()throws Exception{return join(bytes(27,64,27,97,1,29,40,107,4,0,49,65,50,0),bytes(29,40,107,3,0,49,67,4),bytes(29,40,107,3,0,49,69,49),bytes(29,40,107,7,0,49,80,48),ascii("DEMO"),bytes(29,40,107,3,0,49,81,48,10,10,27,97,0));}
    static class Sink extends ByteArrayOutputStream {int largest,flushes;List<Integer> sizes=new ArrayList<>();@Override public synchronized void write(byte[] b,int off,int n){largest=Math.max(largest,n);sizes.add(n);super.write(b,off,n);}@Override public void flush(){flushes++;}}
    static void reject(byte[] b){try{TicketWirePacing.plan(b,128,20);throw new AssertionError("accepted bad header");}catch(IllegalArgumentException good){assertions++;}}
    public static void main(String[] a)throws Exception{
        byte[] plain=join(ascii("LUCE PHOTO COLLECTION\n"),qr(),ascii("SCAN\n"));
        TicketWirePacing.Plan p=TicketWirePacing.plan(plain,128,20);
        yes(!p.photo);yes(p.chunk==128);yes(p.delay==20);yes(p.drain==400);yes(p.timeoutSeconds==30);yes(p.settleAt==-1);
        Sink s=new Sink();List<Long> delays=new ArrayList<>();int[] marks={0};TicketWirePacing.write(s,plain,p,()->{},()->marks[0]++,delays::add);
        yes(Arrays.equals(plain,s.toByteArray()));yes(marks[0]==s.sizes.size());yes(s.flushes==1);yes(delays.get(delays.size()-1)==400);
        byte[] data=new byte[32*192];new Random(47).nextBytes(data);System.arraycopy(bytes(29,118,48,0,48,0,255,255),0,data,64,8);
        byte[] header=ascii("TEST\n");byte[] image=join(bytes(29,118,48,0,32,0,192,0),data);
        byte[] packet=join(header,image,qr(),ascii("FOOTER\n"));
        p=TicketWirePacing.plan(packet,128,20);yes(p.photo);yes(p.chunk==64);yes(p.delay==60);yes(p.timeoutSeconds==90);yes(p.drain==2200);yes(p.settleAt==header.length+image.length);
        Sink photo=new Sink();List<Integer> positions=new ArrayList<>();delays.clear();marks[0]=0;
        TicketWirePacing.write(photo,packet,p,()->{},()->marks[0]++,ms->{delays.add(ms);if(ms==1200)positions.add(photo.size());});
        yes(Arrays.equals(packet,photo.toByteArray()));yes(photo.largest<=64);yes(photo.flushes==2);yes(positions.equals(List.of(header.length+image.length)));yes(delays.get(delays.size()-1)==2200);yes(marks[0]==photo.sizes.size());yes(delays.contains(60L));
        byte[] shortImage=join(bytes(29,118,48,0,1,0,2,0),bytes(1,2),qr());yes(TicketWirePacing.plan(shortImage,128,20).photo);
        byte[] band=join(bytes(27,42,33,8,0),new byte[24],bytes(10),qr());yes(TicketWirePacing.plan(band,128,20).settleAt==30);
        reject(bytes(29,118,48,0,1,0,2,0,1));reject(bytes(29,118,48));reject(bytes(29,40,107,255,255));reject(bytes(27,42,33,8,0,1));reject(new byte[65537]);
        Sink partial=new Sink();marks[0]=0;try{TicketWirePacing.write(partial,packet,p,()->{if(partial.size()>0)throw new InterruptedIOException("cancel");},()->marks[0]++,ms->{});throw new AssertionError();}catch(InterruptedIOException good){assertions++;}
        yes(partial.size()==64);yes(marks[0]==1);
        marks[0]=0;int[] attempts={0};OutputStream failing=new OutputStream(){public void write(int b)throws IOException{throw new IOException();}public void write(byte[] b,int off,int n)throws IOException{attempts[0]++;yes(marks[0]==1);throw new IOException("partial possible");}};
        try{TicketWirePacing.write(failing,packet,p,()->{},()->marks[0]++,ms->{});throw new AssertionError();}catch(IOException good){assertions++;}yes(attempts[0]==1);
        TicketInfoLayout layout=new TicketInfoLayout();EnumMap<TicketInfoLayout.Field,String> values=new EnumMap<>(TicketInfoLayout.Field.class);values.put(TicketInfoLayout.Field.HEADER,"LUCE\nPHOTO COLLECTION");values.put(TicketInfoLayout.Field.EVENT,"TESTING");values.put(TicketInfoLayout.Field.REFERENCE,"REF TEST");values.put(TicketInfoLayout.Field.FOOTER,"THANK YOU");
        layout.set(TicketInfoLayout.Field.HEADER,true,TicketInfoLayout.Alignment.CENTER);layout.set(TicketInfoLayout.Field.REFERENCE,false,TicketInfoLayout.Alignment.LEFT);layout.set(TicketInfoLayout.Field.FOOTER,true,TicketInfoLayout.Alignment.RIGHT);
        byte[] text=layout.textBlock(values,TicketInfoLayout.Field.HEADER,TicketInfoLayout.Field.EVENT,TicketInfoLayout.Field.REFERENCE,TicketInfoLayout.Field.FOOTER);
        yes(Arrays.equals(text,join(bytes(27,97,1),ascii("LUCE\nPHOTO COLLECTION\n"),bytes(27,97,0),ascii("TESTING\n"),bytes(27,97,2),ascii("THANK YOU\n"),bytes(27,97,0))));
        yes(!new String(text,StandardCharsets.US_ASCII).contains("REF TEST"));
        for(String bad:List.of("bad\u001b@","\u4e2d","a\rb","x".repeat(257),"x\n".repeat(9))){try{TicketInfoLayout.checkedText(bad);throw new AssertionError();}catch(IllegalArgumentException good){assertions++;}}
        System.out.println("PASS ticket pacing and field-layout component: "+assertions+" assertions");
    }
}
