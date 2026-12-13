package app.lensdrop.transfer;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import java.util.EnumMap;
import java.util.Locale;
import java.util.function.Consumer;

/** Native dialog integration candidate. Save and print callbacks are intentionally owned by
 * the host Activity: the existing production scope/guest/printer/ledger guards must surround them. */
final class TicketDesigner48 {
    private static final String DEMO_SCOPE="https://example.invalid|demo-event|demo-device";
    private static final String DEMO_ID="11111111-1111-4111-8111-111111111111",DEMO_DELIVERY="22222222-2222-4222-8222-222222222222";
    private static final String DEMO_URL="https://example.invalid/p/00000000000000000000000000000000";
    private final Activity host;
    private final TicketLayout48 initial;
    private final Consumer<TicketLayout48> save;
    private final Consumer<TicketPacket48.Snapshot> test;
    private final EnumMap<TicketLayout48.Field,CheckBox> visible=new EnumMap<>(TicketLayout48.Field.class);
    private final EnumMap<TicketLayout48.Field,Spinner> align=new EnumMap<>(TicketLayout48.Field.class);
    private final EnumMap<TicketLayout48.Field,EditText> text=new EnumMap<>(TicketLayout48.Field.class);
    private LinearLayout preview,controls;
    private TextView report;
    private CheckBox photo,levels,gentle,balanced,cinema;
    private EditText banner,date,tagline,caption;
    private Spinner aspect,size,photoAlign,brightness,contrast,profile,photoGap,footerGap;
    private boolean ready;
    private TicketDesigner48(Activity host,TicketLayout48 initial,Consumer<TicketLayout48> save,Consumer<TicketPacket48.Snapshot> test){this.host=host;this.initial=TicketLayout48.parse(initial.serialize());this.save=save;this.test=test;}
    static void open(Activity host,TicketLayout48 initial,Consumer<TicketLayout48> save,Consumer<TicketPacket48.Snapshot> test){new TicketDesigner48(host,initial,save,test).show();}
    private LinearLayout column(){LinearLayout v=new LinearLayout(host);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private TextView label(LinearLayout box,String s){TextView v=new TextView(host);v.setText(s);v.setTextColor(0xff203238);v.setPadding(0,TicketPreview48.dp(host,5),0,TicketPreview48.dp(host,5));box.addView(v);return v;}
    private CheckBox check(LinearLayout box,String name,boolean checked){CheckBox v=new CheckBox(host);v.setText(name);v.setChecked(checked);box.addView(v);v.setOnCheckedChangeListener((button,value)->refresh());return v;}
    private Spinner picker(LinearLayout box,String title,String[] options,int selected){label(box,title);Spinner v=new Spinner(host);ArrayAdapter<String> adapter=new ArrayAdapter<>(host,android.R.layout.simple_spinner_item,options);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);v.setAdapter(adapter);v.setSelection(selected);box.addView(v);v.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View view,int pos,long id){refresh();}public void onNothingSelected(AdapterView<?> p){}});return v;}
    private EditText input(LinearLayout box,String s){EditText e=new EditText(host);e.setSingleLine(true);e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});e.setText(s);e.setSaveEnabled(false);box.addView(e);e.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){refresh();}public void afterTextChanged(Editable e){}});return e;}
    private TicketLayout48 draft(){TicketLayout48 t=new TicketLayout48();t.cinema=cinema.isChecked();t.banner=banner.getText().toString();t.date=date.getText().toString();t.tagline=tagline.getText().toString();t.caption=caption.getText().toString();t.photo=photo.isChecked();t.autoLevels=levels.isChecked();t.gentle=gentle.isChecked();t.rowBalanced=balanced.isChecked();t.profile=TicketWirePacing.Profile.values()[profile.getSelectedItemPosition()];t.photoGap=photoGap.getSelectedItemPosition()*8;t.footerGap=footerGap.getSelectedItemPosition()*8;t.aspect=GameBoyPhoto48.Aspect.values()[aspect.getSelectedItemPosition()];t.size=GameBoyPhoto48.Size.values()[size.getSelectedItemPosition()];t.photoAlign=TicketLayout48.Align.values()[photoAlign.getSelectedItemPosition()];t.brightness=-40+brightness.getSelectedItemPosition();t.contrast=50+contrast.getSelectedItemPosition();for(TicketLayout48.Field f:TicketLayout48.Field.values())t.set(f,visible.get(f).isChecked(),TicketLayout48.Align.values()[align.get(f).getSelectedItemPosition()],f.editable?text.get(f).getText().toString():f.initial);t.validate();return t;}
    private static String[] numbers(int from,int to){String[] v=new String[to-from+1];for(int i=from;i<=to;i++)v[i-from]=Integer.toString(i);return v;}
    private static byte[] demoGray(GameBoyPhoto48.Aspect aspect){int h=aspect.height;byte[] gray=new byte[128*h];for(int y=0;y<h;y++)for(int x=0;x<128;x++){double u=x/127.0,v=y/(double)(h-1);double sky=225-85*v+20*Math.cos(u*7);boolean mountain=v>0.47+0.15*Math.sin(u*7)+0.08*Math.cos(u*16);if(mountain)sky=100+45*Math.sin(u*11)+55*v;boolean person1=Math.pow((u-.38)/.085,2)+Math.pow((v-.36)/.13,2)<1 || v>.49&&v<.96&&Math.abs(u-.38)<.085+(v-.49)*.24;boolean person2=Math.pow((u-.64)/.075,2)+Math.pow((v-.4)/.12,2)<1 || v>.52&&v<.96&&Math.abs(u-.64)<.073+(v-.52)*.19;if(person1)sky=45+35*u;if(person2)sky=160+45*v;gray[y*128+x]=(byte)Math.max(0,Math.min(255,(int)sky));}return gray;}
    private void refresh(){if(!ready)return;try{TicketLayout48 t=draft();GameBoyPhoto48.Raster r=t.photo?GameBoyPhoto48.render(demoGray(t.aspect),t.aspect,t.size,t.autoLevels,t.brightness,t.contrast,t.gentle,t.rowBalanced):null;TicketPacket48.Snapshot s=TicketPacket48.prepare(DEMO_SCOPE,DEMO_ID,DEMO_DELIVERY,"S0001",DEMO_URL,"SAMPLE EVENT",t,r,false);preview.removeAllViews();preview.addView(TicketPreview48.view(host,s,true));report.setText(r==null?"QR-only sample. Mandatory native QR retained.":String.format(Locale.ROOT,"%d x %d dots | %,d raster bytes | %.1f%% black dots",r.width,r.height,r.bytes().length,r.coverage()*100));}catch(RuntimeException e){report.setText("Invalid draft: "+e.getMessage());}}
    private void show(){
        ScrollView scroll=new ScrollView(host);LinearLayout root=column();int pad=TicketPreview48.dp(host,14);root.setPadding(pad,pad,pad,pad);scroll.addView(root);
        label(root,"Design your paper ticket / 設計相片票. Classic keeps the existing layout. Cinema uses a banner, title, dashed rules, photo and guest number above QR. Printer text is ASCII only; blank custom lines are omitted.");
        label(root,"Sample illustration and demo QR (no live guest). Diagnostic print uses fixed test tones independently of brightness/contrast. The printer renders its own native QR; compare the paper.");preview=column();root.addView(preview);report=label(root,"");controls=column();root.addView(controls);
        cinema=check(controls,"Cinema Ticket / 電影票版面",initial.cinema);
        Button applyCinema=new Button(host);applyCinema.setText("Cinema preset - Retro Mini / 快速電影票");controls.addView(applyCinema);applyCinema.setOnClickListener(v->cinemaPreset(false));Button fullCinema=new Button(host);fullCinema.setText("Cinema preset - RetroBooth full width");controls.addView(fullCinema);fullCinema.setOnClickListener(v->cinemaPreset(true));
        label(controls,"Cinema banner (blank hides)");banner=input(controls,initial.banner);
        label(controls,"Cinema date (optional)");date=input(controls,initial.date);
        label(controls,"Cinema tagline (optional)");tagline=input(controls,initial.tagline);
        label(controls,"Caption below photo (optional)");caption=input(controls,initial.caption);
        photo=check(controls,"Include Game Boy-style photo",initial.photo);levels=check(controls,"Auto contrast (2nd-98th percentile)",initial.autoLevels);gentle=check(controls,"Gentle thermal dots (less solid black)",initial.gentle);
        aspect=picker(controls,"Aspect ratio",new String[]{"Game Boy 8:7","Classic 4:3","Widescreen 16:9"},initial.aspect.ordinal());size=picker(controls,"Raster size",new String[]{"Compact / 256 dots wide","RetroBooth Full / 384 dots wide","Retro Mini / 192 dots wide","Direct Dot / 128 dots wide"},initial.size.ordinal());photoAlign=picker(controls,"Photo alignment",new String[]{"Left","Center","Right"},initial.photoAlign.ordinal());brightness=picker(controls,"Brightness (-40 to +40)",numbers(-40,40),initial.brightness+40);contrast=picker(controls,"Contrast (%)",numbers(50,150),initial.contrast-50);
        balanced=check(controls,"Row-balanced dithering (experimental, keep Game Boy texture)",initial.rowBalanced);
        profile=picker(controls,"Photo transmission profile (faster modes diagnostic-first)",new String[]{"Safe 64 / 60ms","Balanced 128 / 30ms","Fast 128 / 20ms (experimental)"},initial.profile.ordinal());
        photoGap=picker(controls,"Extra space after photo (dots)",new String[]{"0","8","16","24","32","40","48"},initial.photoGap/8);
        footerGap=picker(controls,"Extra space after QR (dots)",new String[]{"0","8","16","24","32","40","48"},initial.footerGap/8);
        label(controls,"Printed text fields. Hiding a field does not change guest identity or ticket history.");
        for(TicketLayout48.Field f:TicketLayout48.Field.values()){TicketLayout48.Style s=initial.get(f);visible.put(f,check(controls,"Show "+f.title,s.visible));if(f.editable)text.put(f,input(controls,s.text));align.put(f,picker(controls,f.title+" alignment",new String[]{"Left","Center","Right"},s.align.ordinal()));}
        Button reset=new Button(host);reset.setText("Restore defaults");controls.addView(reset);reset.setOnClickListener(v->restore());
        if(test!=null){Button print=new Button(host);print.setText("Preview diagnostic test pattern (selected printer)");controls.addView(print);print.setOnClickListener(v->{try{TicketPacket48.Snapshot snap=TicketPacket48.diagnostic(draft());ScrollView sv=new ScrollView(host);LinearLayout testPaper=column();label(testPaper,"Printer: "+new Config(host).get("ticket_printer_name")+"\nTest only. No guest URL or ticket ledger entry. Physical output is not confirmed by transmission.\n"+TicketRasterReport48.diagnosticSummary(snap)+"\nProfile: "+snap.layout.profile+". Record actual paper completeness and QR scan after sending.");testPaper.addView(TicketPreview48.view(host,snap));sv.addView(testPaper);new AlertDialog.Builder(host).setTitle("Print ONE test - no guest link").setView(sv).setNegativeButton("Cancel",null).setPositiveButton("Print test",(d,n)->test.accept(snap)).show();}catch(RuntimeException e){report.setText("Test refused: "+e.getMessage());}});}
        AlertDialog dialog=new AlertDialog.Builder(host).setTitle("QR Ticket Designer").setView(scroll).setNegativeButton("Cancel",null).setPositiveButton("Save layout",null).create();ready=true;refresh();dialog.show();dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{save.accept(draft());dialog.dismiss();}catch(RuntimeException e){report.setText("Save refused: "+e.getMessage());}});
    }
    private void cinemaPreset(boolean full){ready=false;cinema.setChecked(true);photo.setChecked(true);size.setSelection((full?GameBoyPhoto48.Size.FULL_WIDTH:GameBoyPhoto48.Size.RETRO_MINI).ordinal());aspect.setSelection(GameBoyPhoto48.Aspect.WIDE_16_9.ordinal());photoAlign.setSelection(TicketLayout48.Align.CENTER.ordinal());levels.setChecked(true);gentle.setChecked(false);balanced.setChecked(false);brightness.setSelection(40);contrast.setSelection(50);for(TicketLayout48.Field f:TicketLayout48.Field.values())align.get(f).setSelection(TicketLayout48.Align.CENTER.ordinal());visible.get(TicketLayout48.Field.EVENT).setChecked(true);visible.get(TicketLayout48.Field.GUEST).setChecked(true);visible.get(TicketLayout48.Field.REFERENCE).setChecked(false);visible.get(TicketLayout48.Field.TICKET).setChecked(false);ready=true;refresh();}
    private void restore(){ready=false;TicketLayout48 t=new TicketLayout48();cinema.setChecked(t.cinema);banner.setText(t.banner);date.setText(t.date);tagline.setText(t.tagline);caption.setText(t.caption);photo.setChecked(t.photo);levels.setChecked(t.autoLevels);gentle.setChecked(t.gentle);balanced.setChecked(t.rowBalanced);profile.setSelection(t.profile.ordinal());photoGap.setSelection(t.photoGap/8);footerGap.setSelection(t.footerGap/8);aspect.setSelection(t.aspect.ordinal());size.setSelection(t.size.ordinal());photoAlign.setSelection(t.photoAlign.ordinal());brightness.setSelection(t.brightness+40);contrast.setSelection(t.contrast-50);for(TicketLayout48.Field f:TicketLayout48.Field.values()){TicketLayout48.Style s=t.get(f);visible.get(f).setChecked(s.visible);align.get(f).setSelection(s.align.ordinal());if(f.editable)text.get(f).setText(s.text);}ready=true;refresh();}
}
