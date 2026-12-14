package app.lensdrop.transfer;

import java.util.LinkedHashMap;
import java.util.Map;

/** Process-only cache: scope, capture identity, freshly verified original hash and all pixel parameters.
 * No decoded JPEG, guest URL or raw source path is cached. Callers must verify before lookup. */
final class TicketRasterCache491 {
    private static final int MAX=8;
    private final LinkedHashMap<String,GameBoyPhoto48.Raster> entries=new LinkedHashMap<>(16,.75f,true);
    static String key(String scope,String capture,String hash,TicketLayout48 l){
        return scope+"\n"+capture+"\n"+hash+"\n"+l.size+"|"+l.aspect+"|"+l.autoLevels+"|"+l.brightness+"|"+l.contrast+"|"+l.gentle+"|"+l.rowBalanced;
    }
    synchronized GameBoyPhoto48.Raster get(String key){return entries.get(key);}
    synchronized void put(String key,GameBoyPhoto48.Raster value){if(value==null)return;entries.put(key,value);while(entries.size()>MAX){String oldest=entries.keySet().iterator().next();entries.remove(oldest);}}
    synchronized void clear(){entries.clear();}
    synchronized int size(){return entries.size();}
    static final class Timing {long totalMs,verifyMs,decodeMs,renderMs;boolean cacheHit,reusedPinned;}
}
