package app.lensdrop.transfer;

import java.security.MessageDigest;
import java.util.Locale;

/** Guest report contains dimensions and dot counts only, never a stable image fingerprint.
 * An exact digest is available for the public, deterministic synthetic test pattern. */
final class TicketRasterReport48 {
    private TicketRasterReport48(){}
    static String summary(GameBoyPhoto48.Raster raster){if(raster==null)return "photo=off";return String.format(Locale.ROOT,"photo=%dx%d row_bytes=%d raster_bytes=%d black_dots=%d max_black_row=%d coverage=%.4f",raster.width,raster.height,raster.rowBytes,raster.bytes().length,raster.blackDots,raster.maxBlackRow,raster.coverage());}
    static String diagnosticSummary(TicketPacket48.Snapshot snapshot){if(!snapshot.diagnostic||snapshot.raster==null)throw new IllegalArgumentException("synthetic diagnostic required");try{byte[] digest=MessageDigest.getInstance("SHA-256").digest(snapshot.raster.bytes());StringBuilder hash=new StringBuilder();for(byte b:digest)hash.append(String.format(Locale.ROOT,"%02x",b&255));return summary(snapshot.raster)+" sha256="+hash;}catch(Exception e){throw new IllegalStateException("raster digest unavailable",e);}}
}
