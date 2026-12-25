package android.content;
import java.io.File;import java.util.*;
public final class Context {
    public static final int MODE_PRIVATE=0;private final File root;private final Map<String,SharedPreferences> prefs=new HashMap<>();public Context(File root){this.root=root;}public Context getApplicationContext(){return this;}public File getFilesDir(){return root;}public synchronized SharedPreferences getSharedPreferences(String name,int mode){return prefs.computeIfAbsent(name,k->new SharedPreferences());}
}
