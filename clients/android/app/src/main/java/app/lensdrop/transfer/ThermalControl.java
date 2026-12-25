package app.lensdrop.transfer;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.os.PowerManager;
import android.os.SystemClock;
import java.util.Locale;

/** Reads Android's existing sensors; never modifies system protection. One instance per upload worker. */
final class ThermalControl {
    static final class Reading {
        final int status,temp,percent; final boolean charging;
        Reading(int status,int temp,int percent,boolean charging){this.status=status;this.temp=temp;this.percent=percent;this.charging=charging;}
    }
    private long sampledAt=-1;
    private Reading cached;
    static ThermalPolicy.Mode mode(SharedPreferences prefs){
        try{return ThermalPolicy.Mode.parse(prefs.getString(ThermalPolicy.KEY,null));}
        catch(ClassCastException e){return ThermalPolicy.Mode.ADAPTIVE;}
    }
    static Reading read(Context context){
        int status=-1,temp=ThermalPolicy.UNKNOWN_TEMP,percent=-1;boolean charging=false;
        try{PowerManager power=context.getSystemService(PowerManager.class);if(power!=null)status=power.getCurrentThermalStatus();}catch(RuntimeException ignored){}
        try{
            Intent battery=context.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if(battery!=null){
                if(battery.hasExtra(BatteryManager.EXTRA_TEMPERATURE))temp=battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,ThermalPolicy.UNKNOWN_TEMP);
                int level=battery.getIntExtra(BatteryManager.EXTRA_LEVEL,-1),scale=battery.getIntExtra(BatteryManager.EXTRA_SCALE,-1);
                if(level>=0&&scale>0&&level<=scale)percent=(int)(100L*level/scale);
                charging=battery.getIntExtra(BatteryManager.EXTRA_PLUGGED,0)!=0;
            }
        }catch(RuntimeException ignored){}
        return new Reading(status,temp,percent,charging);
    }
    ThermalPolicy.Decision decision(Context context,SharedPreferences prefs){
        long now=SystemClock.elapsedRealtime();
        if(cached==null||now<sampledAt||now-sampledAt>=1000){cached=read(context);sampledAt=now;}
        return ThermalPolicy.evaluate(mode(prefs),cached.status,cached.temp,cached.percent,cached.charging);
    }
    static String describe(Context context,SharedPreferences prefs){
        Reading r=read(context);ThermalPolicy.Mode mode=mode(prefs);
        ThermalPolicy.Decision d=ThermalPolicy.evaluate(mode,r.status,r.temp,r.percent,r.charging);
        String temp=ThermalPolicy.knownTemp(r.temp)?String.format(Locale.ROOT,"%.1f C",r.temp/10.0):"Unavailable";
        return "Mode: "+mode.label+"\nAndroid thermal status: "+ThermalPolicy.statusName(r.status)+"\nBattery temperature: "+temp+"\nBattery: "+(r.percent>=0?r.percent+"%":"Unavailable")+(r.charging?" (charging)":"")+"\n"+(d.pause!=null?d.pause:d.chunkDelayMs>0?"Reduced photo-transfer speed while warm.":"Photo-transfer thermal gate clear.");
    }
    static void pace(int delayMs){if(delayMs<=0)return;try{Thread.sleep(delayMs);}catch(InterruptedException e){Thread.currentThread().interrupt();}}
}
