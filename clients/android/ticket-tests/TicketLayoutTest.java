package app.lensdrop.transfer;
import java.util.*;
import java.nio.charset.StandardCharsets;
public final class TicketLayoutTest {
    static int n; static void yes(boolean b,String s){if(!b)throw new AssertionError(s);n++;System.out.println("PASS "+s);}
    static void reject(Runnable r,String s){boolean bad=false;try{r.run();}catch(IllegalArgumentException e){bad=true;}yes(bad,s);}
    static boolean contains(byte[] a,byte[] b){outer:for(int i=0;i<=a.length-b.length;i++){for(int j=0;j<b.length;j++)if(a[i+j]!=b[j])continue outer;return true;}return false;}
    public static void main(String[] args){
        String scope="https://example.org|e|d",url="https://example.org/p/0123456789abcdef0123456789abcdef",id="12345678-1234-4123-8123-123456789abc",delivery="fedcba98-1234-4123-8123-123456789abc",label="S0015";
        TicketLayout d=TicketLayout.defaults();byte[] old=TicketProtocol.packet(scope,id,delivery,label,url);
        yes(Arrays.equals(old,d.packet(scope,id,delivery,label,url,null)),"Default QR-only packet byte-identical");
        TicketLayout l=new TicketLayout("LUCE STUDIO","HAPPY HOLIDAYS","THANK YOU","@luce.studiohk","",true);
        byte[] qr=TicketProtocol.nativeQr(url),text=l.packet(scope,id,delivery,label,url,null);
        yes(contains(text,qr),"Exact native QR command sequence unchanged");
        String t=new String(text,StandardCharsets.US_ASCII);
        yes(t.contains("LUCE STUDIO\nHAPPY HOLIDAYS\nS0015\nREF FEDCBA98\nTICKET 12345678\n"),"Header and pinned identity order");
        yes(t.contains("SCAN TO VIEW YOUR PHOTOS\nTHANK YOU\n@luce.studiohk\nNot a photo-print entitlement.\n"),"Footer lines and mandatory disclaimer");
        reject(()->new TicketLayout("a\n\u001b@","","","","",false),"No text command injection");
        reject(()->TicketLayout.line("\u4e00"),"Non-ASCII rejected");reject(()->TicketLayout.line("x".repeat(33)),"Line length bounded");yes(TicketLayout.line("x".repeat(32)).length()==32,"32 ASCII characters accepted");
        reject(()->l.packet("https://other.org|e|d",id,delivery,label,url,null),"Cross-origin URL rejected");
        reject(()->l.packet(scope,id,delivery,"wrong",url,null),"Invalid label rejected");
        reject(()->TicketLayout.pixelArt(new int[1]),"Raster shape bounded");
        int[] colors={0xff000000,0xff555555,0xffaaaaaa,0xffffffff,0x00000000};int[] expected={4,3,1,0,0};
        for(int i=0;i<colors.length;i++){int[] pixels=new int[TicketLayout.PIXEL_W*TicketLayout.PIXEL_H];Arrays.fill(pixels,colors[i]);TicketLayout.Raster r=TicketLayout.pixelArt(pixels);int count=0;for(int y=0;y<2;y++)for(int x=0;x<2;x++)if(r.black(x,y))count++;yes(count==expected[i],"Four-tone / alpha pattern "+i);byte[] command=r.command();yes(command.length==6152&&Arrays.equals(Arrays.copyOf(command,8),TicketProtocol.b(29,118,48,0,32,0,192,0)),"Raster byte length and header "+i);}
        int[] px=new int[TicketLayout.PIXEL_W*TicketLayout.PIXEL_H];Arrays.fill(px,0xff222222);TicketLayout.Raster r=TicketLayout.pixelArt(px);
        byte[] a=l.packet(scope,id,delivery,label,url,r);yes(a.length<=TicketLayout.MAX_PACKET&&a.length>2048,"Raster packet bounded and expanded");yes(contains(a,r.command())&&contains(a,qr),"Exact photo and native QR in same packet");
        reject(()->d.packet(scope,id,delivery,label,url,r),"Photo-off rejects raster");
        byte[] mutated=r.command();mutated[8]=0;yes(r.black(0,0),"Raster command copy cannot mutate preview");
        System.out.println("PASS "+n+" ticket layout assertions (not printer hardware)");
    }
}
