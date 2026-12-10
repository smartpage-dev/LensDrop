package app.lensdrop.transfer;

import android.content.Context;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.UUID;

/** Private event/device-scoped durable link and assignment journal, separate from WatchLedger.
 * Guest URLs never enter redacted diagnostics. Atomic record replacement and file fsync;
 * no promise of power-loss durability for directory metadata on all Android filesystems. */
final class UsbGuestJournal {
    private static final Object LOCK=new Object();
    private final File root;private final String scope;
    UsbGuestJournal(Context c,String scope)throws Exception{this.scope=scope;byte[] digest=MessageDigest.getInstance("SHA-256").digest(scope.getBytes(StandardCharsets.UTF_8));StringBuilder h=new StringBuilder();for(byte b:digest)h.append(String.format(java.util.Locale.ROOT,"%02x",b&255));root=new File(new File(c.getFilesDir(),"usb-guest-v1"),h.toString());}
    private File file(String key){if(!key.matches("[a-z0-9-]{1,64}"))throw new IllegalArgumentException("Invalid guest record key");return new File(root,key);}
    private String get(String key)throws IOException {File f=file(key);if(!f.exists())return null;if(!f.isFile()||Files.isSymbolicLink(f.toPath())||f.length()>8192)throw new IOException("Invalid guest record");return new String(Files.readAllBytes(f.toPath()),StandardCharsets.UTF_8);}
    private void put(String key,String value)throws IOException {if(!root.isDirectory()&&!root.mkdirs()&&!root.isDirectory())throw new IOException("Guest journal unavailable");File dest=file(key),tmp=File.createTempFile("guest-",".tmp",root);try{try(FileOutputStream out=new FileOutputStream(tmp)){out.write(value.getBytes(StandardCharsets.UTF_8));out.getFD().sync();}Files.move(tmp.toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}finally{Files.deleteIfExists(tmp.toPath());}}
    String pendingGroup()throws IOException{synchronized(LOCK){String id=get("new-group");if(id==null){id=UUID.randomUUID().toString();put("new-group",id);}return UsbGuestRules.uuid(id);}}
    void finishGroup(String id)throws IOException{synchronized(LOCK){if(!id.equals(get("new-group")))throw new IllegalStateException("Group draft changed");Files.delete(file("new-group").toPath());}}
    void pin(String photo,String group)throws IOException{synchronized(LOCK){String key="assignment-"+UsbGuestRules.uuid(photo);UsbGuestRules.pinned(get(key),group);put(key,group);}}
    void confirm(String photo,String group)throws IOException{synchronized(LOCK){if(!group.equals(pinnedGroup(photo)))throw new IllegalStateException("Assignment confirmation does not match pinned guest");put("confirmed-"+UsbGuestRules.uuid(photo),group);}}
    String pinnedGroup(String photo)throws IOException{return get("assignment-"+UsbGuestRules.uuid(photo));}
    void save(JSONObject link,String kind)throws Exception {synchronized(LOCK){String id=link.getString("id"),label=link.getString("label"),path=link.getString("guest_path");if(!kind.equals(link.getString("kind"))||(link.has("state")&&!"open".equals(link.getString("state"))))throw new IllegalStateException("Guest link unavailable");UsbGuestRules.link(scope,id,kind,label,path);JSONObject old=read(id);if(old!=null&&(!old.getString("guest_path").equals(path)||!old.getString("kind").equals(kind)))throw new IllegalStateException("Guest link identity changed; review required");put("link-"+id,String.join("\t",id,kind,label,path));}}
    JSONObject read(String id)throws Exception {if(id==null)return null;String text=get("link-"+UsbGuestRules.uuid(id));if(text==null)return null;String[] x=text.split("\t",-1);if(x.length!=4||!id.equals(x[0]))throw new IllegalStateException("Guest cache identity mismatch");UsbGuestRules.link(scope,id,x[1],x[2],x[3]);return new JSONObject().put("id",id).put("kind",x[1]).put("label",x[2]).put("guest_path",x[3]).put("state","open");}
    JSONObject diagnostics()throws Exception {int group=0,single=0,pins=0,confirmed=0,invalid=0;boolean draft=false;File[] files=root.listFiles();if(files==null&&root.exists())throw new IOException("Guest journal unavailable");if(files!=null)for(File f:files){String n=f.getName();try{if(n.equals("new-group")){UsbGuestRules.uuid(get(n));draft=true;}else if(n.startsWith("link-")){JSONObject link=read(n.substring(5));if("group".equals(link.getString("kind")))group++;else single++;}else if(n.startsWith("assignment-")){UsbGuestRules.uuid(n.substring(11));UsbGuestRules.uuid(get(n));pins++;}else if(n.startsWith("confirmed-")){String photo=UsbGuestRules.uuid(n.substring(10));if(!UsbGuestRules.uuid(get(n)).equals(pinnedGroup(photo)))throw new IllegalStateException("Unmatched receipt");confirmed++;}}catch(Exception e){invalid++;}}return new JSONObject().put("schema","lensdrop.usb.guest/1").put("scope","selected-event-only").put("cached_group_links",group).put("cached_single_links",single).put("pinned_group_assignment_intents",pins).put("locally_confirmed_group_receipts",confirmed).put("unconfirmed_group_intents",Math.max(0,pins-confirmed)).put("pending_group_creation",draft).put("invalid_records",invalid).put("limits","Cached links and intents only; no cloud membership or publication audit.");}
    static JSONObject cached(Context c,String scope,String id)throws Exception {if(id==null||!id.matches("[0-9a-f-]{36}"))return null;return new UsbGuestJournal(c,scope).read(id);}
}
