package app.lensdrop.transfer.usb;
import java.util.*;
/** Session-only comparison of exact payload hashes; once inconsistent, never clear in that session. */
final class RepeatHashes {
    enum Result { FIRST, MATCH, CONFLICT, LIMIT }
    private final Map<Integer,String> first=new HashMap<>();private final Set<Integer> conflicts=new HashSet<>();
    Result record(int handle,String hash){if(conflicts.contains(handle))return Result.CONFLICT;String old=first.get(handle);if(old!=null){if(old.equals(hash))return Result.MATCH;conflicts.add(handle);return Result.CONFLICT;}if(first.size()>=4096)return Result.LIMIT;first.put(handle,hash);return Result.FIRST;}
}
