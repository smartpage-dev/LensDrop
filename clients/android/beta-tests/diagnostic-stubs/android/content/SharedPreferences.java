package android.content;
import java.util.*;
public final class SharedPreferences {
    private final Map<String,Object> values=new HashMap<>();
    public synchronized String getString(String key,String fallback){return (String)values.getOrDefault(key,fallback);}
    public synchronized boolean getBoolean(String key,boolean fallback){return (Boolean)values.getOrDefault(key,fallback);}
    @SuppressWarnings("unchecked") public synchronized Set<String> getStringSet(String key,Set<String> fallback){return (Set<String>)values.getOrDefault(key,fallback);}
    public Editor edit(){return new Editor();}public final class Editor {private final Map<String,Object> pending=new HashMap<>();public Editor putString(String k,String v){pending.put(k,v);return this;}public Editor putBoolean(String k,boolean v){pending.put(k,v);return this;}public void apply(){synchronized(SharedPreferences.this){values.putAll(pending);}}}
}
