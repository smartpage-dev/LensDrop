package app.lensdrop.transfer;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import android.content.Context;
/** Local operator qualification, not printer telemetry. Never silently promote a profile. */
final class TicketProfileGate481 {
    static final int REQUIRED=20;
    private static String key(Config c,String scope,String printer,TicketLayout48 l)throws Exception{
        TicketProtocol.printer(printer);
        return "ticket-profile481-"+CloudApi.sha((scope+"|"+printer+"|"+l.profile+"|"+l.size+"|"+l.aspect+"|"+l.gentle+"|"+l.rowBalanced+(l.cinema?"|CINEMA":"")).getBytes(StandardCharsets.UTF_8));
    }
    static TicketWirePacing.Profile selected(Config c,String scope,String printer,TicketPacket48.Snapshot s){
        if(s.raster==null||s.layout.profile==TicketWirePacing.Profile.SAFE)return TicketWirePacing.Profile.SAFE;
        try{String k=key(c,scope,printer,s.layout);if(!c.get(k+"-pending").isEmpty()||count(c,k)<REQUIRED)return TicketWirePacing.Profile.SAFE;
            GameBoyPhoto48.Raster pattern=GameBoyPhoto48.diagnosticBalanced(s.layout.aspect,s.layout.size,s.layout.gentle,s.layout.rowBalanced);
            return s.raster.maxBlackRow<=pattern.maxBlackRow&&s.raster.coverage()<=pattern.coverage()?s.layout.profile:TicketWirePacing.Profile.SAFE;
        }catch(Exception e){return TicketWirePacing.Profile.SAFE;}
    }
    private static int count(Config c,String k){try{return Math.min(REQUIRED,Math.max(0,Integer.parseInt(c.get(k+"-count"))));}catch(Exception e){return 0;}}
    static final class Attempt {
        final String key,id;final int prior;Attempt(String k,String i,int n){key=k;id=i;prior=n;}
    }
    static Attempt begin(Config c,String scope,String printer,TicketPacket48.Snapshot s)throws Exception{
        if(!s.diagnostic||s.layout.profile==TicketWirePacing.Profile.SAFE)return null;
        String k=key(c,scope,printer,s.layout),id=UUID.randomUUID().toString();int n=c.get(k+"-pending").isEmpty()?count(c,k):0;
        if(!c.prefs.edit().putString(k+"-pending",id).putString(k+"-count","0").commit())throw new IllegalStateException("Cannot persist test attempt");return new Attempt(k,id,n);
    }
    static synchronized int observe(Config c,Attempt a,boolean pass){if(a==null||!a.id.equals(c.get(a.key+"-pending")))return 0;int n=pass?Math.min(REQUIRED,a.prior+1):0;return c.prefs.edit().putString(a.key+"-pending","").putString(a.key+"-count",Integer.toString(n)).commit()?n:0;}
    static void invalidate(Config c,String scope,String printer,TicketPacket48.Snapshot s){if(s.layout.profile==TicketWirePacing.Profile.SAFE)return;try{String k=key(c,scope,printer,s.layout);c.prefs.edit().putString(k+"-count","0").putString(k+"-pending","").commit();}catch(Exception ignored){}}
    private TicketProfileGate481(){}
}
