package app.lensdrop.transfer;
import android.app.Activity;
import android.os.Bundle;
import android.text.*;
import android.widget.*;

/** Event/device-local QR ticket designer. Sample preview cannot print or issue a guest URL. */
public final class TicketDesignerActivity extends Activity {
    private Config config;private String scope;private final EditText[] fields=new EditText[5];private CheckBox photo;private LinearLayout paper;private TextView status;private TicketLayout.Raster sample;
    @Override public void onCreate(Bundle state){super.onCreate(state);config=new Config(this);scope=config.get("scope");
        LinearLayout page=LuceUi.screen(this,"QR Ticket Designer","Customize paper for this event on this phone. The guest QR and ticket identity stay fixed.",true);
        if(scope.isEmpty()){LuceUi.notice(this,page,"Pair an event first.");return;}
        TicketLayout saved;try{saved=TicketArtwork.load(config,scope);}catch(Exception e){LuceUi.notice(this,page,"Saved layout unreadable. Reset to default to repair.");saved=TicketLayout.defaults();}
        LinearLayout edit=LuceUi.card(this,page,"Header & footer","Up to 32 printable ASCII characters per line. Blank lines are omitted.");String[] hints={"Header line 1","Header line 2","Footer line 1","Footer line 2","Footer line 3"};String[] values={saved.header1,saved.header2,saved.footer1,saved.footer2,saved.footer3};
        for(int i=0;i<fields.length;i++){LuceUi.label(this,edit,hints[i],13,true);fields[i]=LuceUi.field(this,edit,hints[i],values[i],false);fields[i].setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});}
        photo=LuceUi.check(this,edit,"Print Game Boy-style photo (experimental raster)",saved.photo);LuceUi.label(this,edit,"Uses a small 4-tone monochrome photo. Verify your printer supports raster printing. OFF preserves QR-only printing.",13,false);
        LinearLayout preview=LuceUi.card(this,page,"Live paper preview","Sample artwork and QR placeholder only; no guest information or printer connection.");paper=LuceUi.column(this);preview.addView(paper);status=LuceUi.notice(this,page,"");sample=TicketArtwork.sample();
        TextWatcher watch=new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int n){}public void onTextChanged(CharSequence s,int a,int b,int c){refresh();}public void afterTextChanged(Editable e){}};for(EditText f:fields)f.addTextChangedListener(watch);photo.setOnCheckedChangeListener((b,v)->refresh());
        LuceUi.action(this,page,"Save ticket layout",true,()->{try{TicketArtwork.save(config,scope,layout());status.setText("Saved for this event on this phone.");}catch(Exception e){status.setText("Not saved: check ASCII text and current event.");}});
        LuceUi.action(this,page,"Restore defaults (then Save)",false,()->{TicketLayout d=TicketLayout.defaults();String[] vals={d.header1,d.header2,d.footer1,d.footer2,d.footer3};for(int i=0;i<fields.length;i++)fields[i].setText(vals[i]);photo.setChecked(false);refresh();});refresh();
    }
    private TicketLayout layout(){return new TicketLayout(fields[0].getText().toString(),fields[1].getText().toString(),fields[2].getText().toString(),fields[3].getText().toString(),fields[4].getText().toString(),photo.isChecked());}
    private void refresh(){try{TicketLayout l=layout();TicketArtwork.draw(this,paper,l,l.photo?sample:null,"S0001\nREF SAMPLE00\nTICKET SAMPLE00\n","QR AREA\nSample only — not scannable");status.setText("Preview updated. Save to apply to future ticket attempts.");}catch(Exception e){status.setText("Only printable ASCII text is supported. Correct the line before saving.");}}
}
