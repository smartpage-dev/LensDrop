package app.lensdrop.transfer.usb;

/** Optional LensDrop USB throttling. OS protection is never changed. Pure policy, no queue mutations. */
final class UsbThermalPolicy {
    static final String KEY="usb_thermal_profile_v1";
    enum Mode {
        EXTRA_OFF("Extra limits off (default)"), ADAPTIVE("Adaptive (pace media when warm)"), CONSERVATIVE("Conservative (pause media when warm)");
        final String label; Mode(String label){this.label=label;}
        static Mode parse(String s){if(s==null||s.isEmpty())return EXTRA_OFF;try{return valueOf(s);}catch(IllegalArgumentException e){return CONSERVATIVE;}}
    }
    // Ordinals are part of the privacy-safe diagnostic legend. Append only.
    enum Reason {
        NONE("Ready"), SEVERE("Android Severe or higher: cooling required"), HOT_BATTERY("Battery at least 43 C"), UNKNOWN("Thermal readings unavailable"), LOW_BATTERY("Battery 15% or below: charge before continuing"), WARM_MEDIA("Conservative mode: media paused while warm");
        final String label; Reason(String label){this.label=label;}
    }
    static final class Decision {
        final Reason camera,media; final boolean thumbnails; final long gapMs;
        Decision(Reason camera,Reason media,boolean thumbnails,long gapMs){this.camera=camera;this.media=media;this.thumbnails=thumbnails;this.gapMs=gapMs;}
    }
    static Decision evaluate(Mode mode,int status,int temp,int percent,boolean charging){
        if(mode==null)mode=Mode.CONSERVATIVE;
        boolean validTemp=temp>=-200&&temp<=1000;
        Reason hard=status>=3?Reason.SEVERE:temp>=430?Reason.HOT_BATTERY:status<0&&!validTemp?Reason.UNKNOWN:!charging&&percent>=0&&percent<=15?Reason.LOW_BATTERY:Reason.NONE;
        if(hard!=Reason.NONE)return new Decision(hard,hard,false,0);
        boolean warm=status>=2||(validTemp&&temp>=400);
        if(warm&&mode==Mode.CONSERVATIVE)return new Decision(Reason.NONE,Reason.WARM_MEDIA,false,0);
        if(warm&&mode==Mode.ADAPTIVE)return new Decision(Reason.NONE,Reason.NONE,false,1000);
        return new Decision(Reason.NONE,Reason.NONE,true,0);
    }
    private UsbThermalPolicy(){}
}
