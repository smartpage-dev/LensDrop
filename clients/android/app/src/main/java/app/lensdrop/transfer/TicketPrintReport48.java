package app.lensdrop.transfer;
import android.content.Context;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;
/** Most recent local attempt in current scope, privacy-safe; never claims paper completion. */
final class TicketPrintReport48 {
    private static String key(String scope)throws Exception{return "ticket-raster-report-v2-"+CloudApi.sha(scope.getBytes(StandardCharsets.UTF_8));}
    static void record(Context c,String scope,TicketPacket48.Snapshot s,String outcome,long started){
        try{JSONObject j=new JSONObject().put("at_ms",System.currentTimeMillis()).put("elapsed_ms",Math.max(0,System.currentTimeMillis()-started)).put("diagnostic",s.diagnostic).put("packet_bytes",s.bytes().length).put("outcome",outcome).put("raster",TicketRasterReport48.summary(s.raster)).put("physical_verified",false);
            new Config(c).prefs.edit().putString(key(scope),j.toString()).apply();}catch(Exception ignored){}
    }
    static JSONObject read(Context c,String scope)throws Exception{String raw=new Config(c).get(key(scope));return raw.isEmpty()?new JSONObject().put("status","none"):new JSONObject(raw);}
    private TicketPrintReport48(){}
}
