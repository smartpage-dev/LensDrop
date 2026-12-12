package app.lensdrop.transfer;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Map;

/** Independent field-layout component for integration with the current designer.
 * Only paper text is affected. Guest link, ledger identity, photo and native QR are separate. */
final class TicketInfoLayout {
    enum Field { HEADER, EVENT, GUEST_LABEL, REFERENCE, TICKET_ID, SCAN_INSTRUCTION, UPLOAD_NOTE, ENTITLEMENT_NOTE, FOOTER }
    enum Alignment { LEFT(0), CENTER(1), RIGHT(2); final int code; Alignment(int code){this.code=code;} }
    static final class Style {
        final boolean visible;final Alignment alignment;
        Style(boolean visible,Alignment alignment){if(alignment==null)throw new IllegalArgumentException("alignment");this.visible=visible;this.alignment=alignment;}
    }
    private final EnumMap<Field,Style> styles = new EnumMap<>(Field.class);
    TicketInfoLayout(){for(Field f:Field.values())styles.put(f,new Style(true,Alignment.LEFT));}
    void set(Field f,boolean visible,Alignment alignment){styles.put(f,new Style(visible,alignment));}
    Style get(Field f){return styles.get(f);}
    /** ASCII-only until the actual printer's CJK/raster-text support is verified.
     * All alignment bytes come from enum, never from editable text. */
    static String checkedText(String text){
        if(text==null||text.length()>256)throw new IllegalArgumentException("ticket_text_length");
        for(int i=0;i<text.length();i++){char c=text.charAt(i);if(c!='\n'&&(c<32||c>126))throw new IllegalArgumentException("ticket_text_ascii");}
        if(text.split("\n",-1).length>8)throw new IllegalArgumentException("ticket_text_lines");
        return text;
    }
    byte[] textBlock(Map<Field,String> values,Field... order){
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        for(Field f:order){Style s=get(f);if(!s.visible)continue;
            String text=checkedText(values.getOrDefault(f,""));if(text.trim().isEmpty())continue;
            // At the beginning of a text line, with newline after every visible field.
            out.write(27);out.write(97);out.write(s.alignment.code);
            byte[] bytes=(text.endsWith("\n")?text:text+"\n").getBytes(StandardCharsets.US_ASCII);
            out.write(bytes,0,bytes.length);
            if(out.size()>4096)throw new IllegalArgumentException("ticket_text_packet_bound");
        }
        out.write(27);out.write(97);out.write(0); // reset alignment before photo/native QR or next block
        return out.toByteArray();
    }
}
