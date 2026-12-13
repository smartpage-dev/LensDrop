#!/usr/bin/env python3
"""Compile actual profile qualification code with in-memory preferences, no Android device."""
from pathlib import Path
import tempfile,subprocess
r=Path('app/src/main/java/app/lensdrop/transfer')
with tempfile.TemporaryDirectory() as t:
 p=Path(t);stubs={
 'android/content/Context.java':'package android.content; public class Context {}',
 'app/lensdrop/transfer/Config.java':'''package app.lensdrop.transfer;
 import java.util.*;final class Config{ final Prefs prefs=new Prefs();String get(String k){return prefs.map.getOrDefault(k,"");} static final class Prefs {final Map<String,String> map=new HashMap<>();Editor edit(){return new Editor();}final class Editor{final Map<String,String> next=new HashMap<>();Editor putString(String k,String v){next.put(k,v);return this;}boolean commit(){map.putAll(next);return true;}}}}''',
 'app/lensdrop/transfer/CloudApi.java':'''package app.lensdrop.transfer;final class CloudApi{static String sha(byte[] b)throws Exception{return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(b));}}''',
 'app/lensdrop/transfer/ProfileGateTest.java':'''package app.lensdrop.transfer;
 import java.util.*;public class ProfileGateTest{static int n;static void ck(boolean b){if(!b)throw new AssertionError("gate assertion "+n);n++;}public static void main(String[] args)throws Exception{
 String s="https://example.org|event-a|device-a",other="https://example.org|event-b|device-a",printer="02:00:00:00:00:01",p2="02:00:00:00:00:02",id="11111111-1111-4111-8111-111111111111",d="22222222-2222-4222-8222-222222222222",url="https://example.org/p/"+"a".repeat(32);Config c=new Config();TicketLayout48 l=new TicketLayout48();l.photo=true;l.profile=TicketWirePacing.Profile.BALANCED;l.rowBalanced=true;TicketPacket48.Snapshot test=TicketPacket48.diagnostic(l);byte[] gray=new byte[128*112];Arrays.fill(gray,(byte)180);GameBoyPhoto48.Raster ras=GameBoyPhoto48.render(gray,l.aspect,l.size,false,0,100,l.gentle,l.rowBalanced);TicketPacket48.Snapshot guest=TicketPacket48.prepare(s,id,d,"S0001",url,"EVENT",l,ras,false);
 ck(TicketProfileGate481.selected(c,s,printer,guest)==TicketWirePacing.Profile.SAFE);for(int i=1;i<=20;i++){TicketProfileGate481.Attempt a=TicketProfileGate481.begin(c,s,printer,test);ck(TicketProfileGate481.selected(c,s,printer,guest)==TicketWirePacing.Profile.SAFE);ck(TicketProfileGate481.observe(c,a,true)==i);ck(TicketProfileGate481.observe(c,a,true)==0);}ck(TicketProfileGate481.selected(c,s,printer,guest)==TicketWirePacing.Profile.BALANCED);ck(TicketProfileGate481.selected(c,other,printer,guest)==TicketWirePacing.Profile.SAFE);ck(TicketProfileGate481.selected(c,s,p2,guest)==TicketWirePacing.Profile.SAFE);TicketLayout48 cinema=TicketLayout48.parse(l.serialize());cinema.cinema=true;TicketPacket48.Snapshot cinemaGuest=TicketPacket48.prepare(s,id,d,"S0001",url,"EVENT",cinema,ras,false),cinemaTest=TicketPacket48.diagnostic(cinema);ck(TicketProfileGate481.selected(c,s,printer,cinemaGuest)==TicketWirePacing.Profile.SAFE);for(int j=1;j<=20;j++){TicketProfileGate481.Attempt qa=TicketProfileGate481.begin(c,s,printer,cinemaTest);ck(TicketProfileGate481.observe(c,qa,true)==j);}ck(TicketProfileGate481.selected(c,s,printer,cinemaGuest)==TicketWirePacing.Profile.BALANCED);ck(TicketProfileGate481.selected(c,s,printer,guest)==TicketWirePacing.Profile.BALANCED);
 // The old Compact qualification must never authorize either new raster geometry.
 for(GameBoyPhoto48.Size size:new GameBoyPhoto48.Size[]{GameBoyPhoto48.Size.RETRO_MINI,GameBoyPhoto48.Size.DIRECT_DOT}){
 TicketLayout48 low=TicketLayout48.parse(l.serialize());low.size=size;TicketPacket48.Snapshot pattern=TicketPacket48.diagnostic(low);
 byte[] light=new byte[128*112];Arrays.fill(light,(byte)220);
 GameBoyPhoto48.Raster rr=GameBoyPhoto48.render(light,low.aspect,low.size,false,0,100,low.gentle,low.rowBalanced);
 TicketPacket48.Snapshot gg=TicketPacket48.prepare(s,id,d,"S0001",url,"EVENT",low,rr,false);
 ck(TicketProfileGate481.selected(c,s,printer,gg)==TicketWirePacing.Profile.SAFE);
 for(int i=1;i<=20;i++){TicketProfileGate481.Attempt qa=TicketProfileGate481.begin(c,s,printer,pattern);ck(TicketProfileGate481.selected(c,s,printer,gg)==TicketWirePacing.Profile.SAFE);ck(TicketProfileGate481.observe(c,qa,true)==i);}
 ck(TicketProfileGate481.selected(c,s,printer,gg)==TicketWirePacing.Profile.BALANCED);ck(TicketProfileGate481.selected(c,s,p2,gg)==TicketWirePacing.Profile.SAFE);
 TicketProfileGate481.invalidate(c,s,printer,pattern);ck(TicketProfileGate481.selected(c,s,printer,gg)==TicketWirePacing.Profile.SAFE);
 }
 TicketLayout48 changed=TicketLayout48.parse(l.serialize());changed.rowBalanced=false;TicketPacket48.Snapshot different=TicketPacket48.prepare(s,id,d,"S0001",url,"EVENT",changed,ras,false);ck(TicketProfileGate481.selected(c,s,printer,different)==TicketWirePacing.Profile.SAFE);Arrays.fill(gray,(byte)0);GameBoyPhoto48.Raster dense=GameBoyPhoto48.render(gray,l.aspect,l.size,false,0,100,l.gentle,l.rowBalanced);TicketPacket48.Snapshot dark=TicketPacket48.prepare(s,id,d,"S0001",url,"EVENT",l,dense,false);ck(TicketProfileGate481.selected(c,s,printer,dark)==TicketWirePacing.Profile.SAFE);
 TicketProfileGate481.Attempt unfinished=TicketProfileGate481.begin(c,s,printer,test);TicketProfileGate481.Attempt next=TicketProfileGate481.begin(c,s,printer,test);ck(TicketProfileGate481.observe(c,unfinished,true)==0);ck(TicketProfileGate481.observe(c,next,true)==1);TicketProfileGate481.Attempt failed=TicketProfileGate481.begin(c,s,printer,test);ck(TicketProfileGate481.observe(c,failed,false)==0);ck(TicketProfileGate481.selected(c,s,printer,guest)==TicketWirePacing.Profile.SAFE);TicketProfileGate481.invalidate(c,s,printer,guest);ck(TicketProfileGate481.selected(c,s,printer,guest)==TicketWirePacing.Profile.SAFE);System.out.println("PASS profile gate "+n+" assertions, fake preferences (no hardware)");}}'''}
 for k,v in stubs.items(): f=p/k;f.parent.mkdir(parents=True,exist_ok=True);f.write_text(v)
 src=[r/(x+'.java') for x in ['TicketProfileGate481','TicketProtocol','TicketWirePacing','GameBoyPhoto48','TicketLayout48','TicketPacket48']]
 subprocess.run(['javac','--release','17','-d',str(p/'classes'),*map(str,src),*map(str,p.rglob('*.java'))],check=True,timeout=30)
 subprocess.run(['java','-cp',str(p/'classes'),'app.lensdrop.transfer.ProfileGateTest'],check=True,timeout=20)
