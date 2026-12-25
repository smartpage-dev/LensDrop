package app.lensdrop.transfer.usb;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.LinkedHashSet;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Process-random keyed aliases, stable only within this app process. No UUID, URL or photo hash in export. */
final class PreviewIdentity491 {
    private static final byte[] KEY=new byte[32];static{new SecureRandom().nextBytes(KEY);}
    static long token(String scope,String capture){try{
        Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(KEY,"HmacSHA256"));
        long n=ByteBuffer.wrap(mac.doFinal((scope+"\n"+capture).getBytes(StandardCharsets.UTF_8))).getLong()&((1L<<53)-1);return n==0?1:n;
    }catch(java.security.GeneralSecurityException e){return 0;}}
    private final LinkedHashSet<Long> seen=new LinkedHashSet<>();
    boolean first(long token){if(!seen.add(token))return false;if(seen.size()>512)seen.remove(seen.iterator().next());return true;}
}
