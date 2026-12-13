package app.lensdrop.transfer;

import java.util.EnumMap;
import java.util.Map;
import java.util.Properties;

/** Local template only. No guest identity or source paths stored. */
final class TicketLayout48 {
    enum Align { LEFT(0), CENTER(1), RIGHT(2); final int code; Align(int code){this.code=code;} }
    enum Field {
        HEADER1("Header 1",true,"LUCE PHOTO COLLECTION"), HEADER2("Header 2",true,""),
        EVENT("Event name",false,""), GUEST("Guest number",false,""), REFERENCE("Reference number",false,""), TICKET("Ticket number",false,""),
        SCAN("Scan instruction",true,"SCAN TO VIEW YOUR PHOTOS"), UPLOAD("Upload notice",true,"Photos may still be uploading."),
        ENTITLEMENT("Print entitlement notice",false,"Not a photo-print entitlement."),
        FOOTER1("Footer 1",true,""), FOOTER2("Footer 2",true,""), FOOTER3("Footer 3",true,"");
        final String title,initial;final boolean editable;
        Field(String title,boolean editable,String initial){this.title=title;this.editable=editable;this.initial=initial;}
    }
    static final Field[] TOP={Field.HEADER1,Field.HEADER2,Field.EVENT,Field.GUEST,Field.REFERENCE,Field.TICKET};
    static final Field[] BOTTOM={Field.SCAN,Field.UPLOAD,Field.FOOTER1,Field.FOOTER2,Field.FOOTER3,Field.ENTITLEMENT};
    static final class Style {
        final boolean visible;final Align align;final String text;
        Style(boolean visible,Align align,String text){if(align==null)throw new IllegalArgumentException("alignment");this.visible=visible;this.align=align;this.text=line(text);}
    }
    private final EnumMap<Field,Style> rows=new EnumMap<>(Field.class);
    boolean photo=false,autoLevels=true,gentle=true,rowBalanced=false;
    boolean cinema=false;
    String banner="ADMIT ONE LITTLE MEMORY", date="", tagline="", caption="A LITTLE MEMORY, TO KEEP.";
    int photoGap=0,footerGap=0;
    TicketWirePacing.Profile profile=TicketWirePacing.Profile.SAFE;
    int brightness=0,contrast=100;
    GameBoyPhoto48.Aspect aspect=GameBoyPhoto48.Aspect.GAME_BOY;
    GameBoyPhoto48.Size size=GameBoyPhoto48.Size.COMPACT;
    Align photoAlign=Align.CENTER;
    TicketLayout48(){for(Field f:Field.values())rows.put(f,new Style(f!=Field.EVENT,Align.LEFT,f.initial));}
    Style get(Field f){return rows.get(f);}
    void set(Field f,boolean visible,Align align,String text){if(f==null)throw new IllegalArgumentException("field");rows.put(f,new Style(visible,align,f.editable?text:f.initial));}
    static String line(String text){if(text==null||text.length()>32)throw new IllegalArgumentException("Printable ASCII only; 32 characters per line");for(int i=0;i<text.length();i++)if(text.charAt(i)<32||text.charAt(i)>126)throw new IllegalArgumentException("Printable ASCII only");return text;}
    static String displayLine(String text){if(text==null)return "";StringBuilder b=new StringBuilder();for(int i=0;i<text.length()&&b.length()<32;i++){char c=text.charAt(i);b.append(c>=32&&c<=126?c:'?');}return b.toString();}
    String paper(Field f,Map<Field,String> data){Style s=get(f);if(!s.visible)return "";return f.editable||f==Field.ENTITLEMENT?s.text:displayLine(data.get(f));}
    void validate(){line(banner);line(date);line(tagline);line(caption);if(aspect==null||size==null||photoAlign==null||profile==null||photoGap<0||photoGap>48||footerGap<0||footerGap>48||brightness< -40||brightness>40||contrast<50||contrast>150)throw new IllegalArgumentException("photo settings bounds");}
    Properties serialize(){validate();Properties p=new Properties();p.setProperty("schema","1");p.setProperty("cinema",Boolean.toString(cinema));p.setProperty("banner",banner);p.setProperty("date",date);p.setProperty("tagline",tagline);p.setProperty("caption",caption);p.setProperty("photo",Boolean.toString(photo));p.setProperty("balanced",Boolean.toString(rowBalanced));p.setProperty("photoGap",Integer.toString(photoGap));p.setProperty("footerGap",Integer.toString(footerGap));p.setProperty("profile",profile.name());p.setProperty("levels",Boolean.toString(autoLevels));p.setProperty("gentle",Boolean.toString(gentle));p.setProperty("brightness",Integer.toString(brightness));p.setProperty("contrast",Integer.toString(contrast));p.setProperty("aspect",aspect.name());p.setProperty("size",size.name());p.setProperty("photoAlign",photoAlign.name());for(Field f:Field.values()){Style s=get(f);p.setProperty(f+".visible",Boolean.toString(s.visible));p.setProperty(f+".align",s.align.name());if(f.editable)p.setProperty(f+".text",s.text);}return p;}
    private static boolean flag(Properties p,String key){String v=p.getProperty(key);if(!"true".equals(v)&&!"false".equals(v))throw new IllegalArgumentException("invalid setting "+key);return Boolean.parseBoolean(v);}
    static TicketLayout48 parse(Properties p){if(!"1".equals(p.getProperty("schema")))throw new IllegalArgumentException("layout version");TicketLayout48 t=new TicketLayout48();t.cinema=p.containsKey("cinema")&&flag(p,"cinema");t.banner=p.getProperty("banner",t.banner);t.date=p.getProperty("date",t.date);t.tagline=p.getProperty("tagline",t.tagline);t.caption=p.getProperty("caption",t.caption);t.photo=flag(p,"photo");t.rowBalanced=p.containsKey("balanced")&&flag(p,"balanced");t.photoGap=Integer.parseInt(p.getProperty("photoGap","0"));t.footerGap=Integer.parseInt(p.getProperty("footerGap","0"));t.profile=TicketWirePacing.Profile.valueOf(p.getProperty("profile","SAFE"));t.autoLevels=flag(p,"levels");t.gentle=flag(p,"gentle");t.brightness=Integer.parseInt(p.getProperty("brightness"));t.contrast=Integer.parseInt(p.getProperty("contrast"));t.aspect=GameBoyPhoto48.Aspect.valueOf(p.getProperty("aspect"));t.size=GameBoyPhoto48.Size.valueOf(p.getProperty("size"));t.photoAlign=Align.valueOf(p.getProperty("photoAlign"));for(Field f:Field.values())t.set(f,flag(p,f+".visible"),Align.valueOf(p.getProperty(f+".align")),f.editable?p.getProperty(f+".text"):f.initial);t.validate();return t;}
    boolean legacyText(){if(cinema||footerGap!=0)return false;TicketLayout48 d=new TicketLayout48();for(Field f:Field.values()){Style a=get(f),b=d.get(f);if(a.visible!=b.visible||a.align!=b.align||!a.text.equals(b.text))return false;}return true;}
}
