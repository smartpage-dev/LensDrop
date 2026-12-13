package app.lensdrop.transfer;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Composer. Caller MUST have pinned and verified the guest and eligible image source
 * before rendering. No lookup, reassignment, cloud fetch or print side effect here. */
final class TicketPacket48 {
    static final int MAX_PACKET=32768;
    static final String TEST_URL="https://example.invalid/lensdrop-printer-test";
    static final class Row {final String text;final TicketLayout48.Align align;Row(String text,TicketLayout48.Align align){this.text=text;this.align=align;}}
    static final class Snapshot {
        final String id,delivery,label,url;final GameBoyPhoto48.Raster raster;final TicketLayout48.Align photoAlign;
        final List<Row> top,bottom;final boolean diagnostic;
        final TicketLayout48 layout;
        private final byte[] packet;
        Snapshot(String id,String delivery,String label,String url,GameBoyPhoto48.Raster raster,TicketLayout48.Align photoAlign,List<Row> top,List<Row> bottom,byte[] packet,boolean diagnostic,TicketLayout48 layout){
            this.id=id;this.delivery=delivery;this.label=label;this.url=url;this.raster=raster;this.photoAlign=photoAlign;this.top=Collections.unmodifiableList(new ArrayList<>(top));this.bottom=Collections.unmodifiableList(new ArrayList<>(bottom));this.packet=packet.clone();this.diagnostic=diagnostic;this.layout=TicketLayout48.parse(layout.serialize());
        }
        byte[] bytes(){return packet.clone();}
    }
    private static void write(ByteArrayOutputStream out,byte[] b){out.write(b,0,b.length);if(out.size()>MAX_PACKET)throw new IllegalArgumentException("ticket too large");}
    private static void align(ByteArrayOutputStream out,TicketLayout48.Align a){write(out,new byte[]{27,97,(byte)a.code});}
    private static List<Row> rows(TicketLayout48 cfg,Map<TicketLayout48.Field,String> data,TicketLayout48.Field[] order){List<Row> rows=new ArrayList<>();for(TicketLayout48.Field f:order){String line=cfg.paper(f,data);if(!line.trim().isEmpty())rows.add(new Row(line,cfg.get(f).align));}return rows;}
    private static void text(ByteArrayOutputStream out,List<Row> rows){for(Row r:rows){align(out,r.align);write(out,(r.text+"\n").getBytes(StandardCharsets.US_ASCII));}align(out,TicketLayout48.Align.LEFT);}
    private static void feed(ByteArrayOutputStream out,int dots){if(dots>0)write(out,new byte[]{27,74,(byte)dots});}
    static Snapshot prepare(String scope,String id,String delivery,String label,String url,String eventName,TicketLayout48 cfg,GameBoyPhoto48.Raster image,boolean explicitlyQrOnly){
        TicketProtocol.uuid(id);TicketProtocol.uuid(delivery);TicketProtocol.label(label);TicketProtocol.validateUrlForScope(scope,url);cfg.validate();
        if(!cfg.photo&&image!=null)throw new IllegalArgumentException("photo disabled");
        if(cfg.photo&&image==null&&!explicitlyQrOnly)throw new IllegalStateException("No verified image: explicitly confirm QR-only or cancel");
        if(image!=null&&(image.width!=128*cfg.size.scale||image.height!=cfg.aspect.height*cfg.size.scale))throw new IllegalArgumentException("image/layout mismatch");
        Map<TicketLayout48.Field,String> data=new EnumMap<>(TicketLayout48.Field.class);data.put(TicketLayout48.Field.EVENT,eventName);data.put(TicketLayout48.Field.GUEST,label);data.put(TicketLayout48.Field.REFERENCE,"REF "+delivery.substring(0,8).toUpperCase(Locale.ROOT));data.put(TicketLayout48.Field.TICKET,"TICKET "+id.substring(0,8).toUpperCase(Locale.ROOT));
        List<Row> top=rows(cfg,data,TicketLayout48.TOP),bottom=rows(cfg,data,TicketLayout48.BOTTOM);
        byte[] packet;
        if(image==null&&cfg.legacyText())packet=TicketProtocol.packet(scope,id,delivery,label,url); // exact legacy output
        else {ByteArrayOutputStream out=new ByteArrayOutputStream();write(out,new byte[]{27,64});text(out,top);if(image!=null){align(out,cfg.photoAlign);write(out,image.command());align(out,TicketLayout48.Align.LEFT);feed(out,cfg.photoGap);}write(out,TicketProtocol.nativeQr(url));feed(out,cfg.footerGap);text(out,bottom);write(out,new byte[]{10,10});packet=out.toByteArray();}
        return new Snapshot(id,delivery,label,url,image,cfg.photoAlign,top,bottom,packet,false,cfg);
    }
    /** Marked non-guest diagnostic, no delivery or job ID and no mutation of live settings. */
    static Snapshot diagnostic(TicketLayout48 cfg){cfg.validate();GameBoyPhoto48.Raster image=GameBoyPhoto48.diagnosticBalanced(cfg.aspect,cfg.size,cfg.gentle,cfg.rowBalanced);List<Row> top=new ArrayList<>(),bottom=new ArrayList<>();top.add(new Row("LENSDROP TEST - NO GUEST LINK",TicketLayout48.Align.CENTER));top.add(new Row(image.width+" x "+image.height+" / "+image.bytes().length+" B",TicketLayout48.Align.CENTER));bottom.add(new Row("CHECK VERTICAL EDGES / TONES",TicketLayout48.Align.CENTER));bottom.add(new Row("TEST ONLY - NOT A PHOTO TICKET",TicketLayout48.Align.CENTER));ByteArrayOutputStream out=new ByteArrayOutputStream();write(out,new byte[]{27,64});text(out,top);align(out,cfg.photoAlign);write(out,image.command());align(out,TicketLayout48.Align.LEFT);feed(out,cfg.photoGap);write(out,TicketProtocol.nativeQr(TEST_URL));feed(out,cfg.footerGap);text(out,bottom);write(out,new byte[]{10,10});return new Snapshot(null,null,"TEST ONLY",TEST_URL,image,cfg.photoAlign,top,bottom,out.toByteArray(),true,cfg);}
}
