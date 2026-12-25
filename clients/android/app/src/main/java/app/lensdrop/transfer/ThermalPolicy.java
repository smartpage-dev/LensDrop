package app.lensdrop.transfer;

/** Photo-upload policy only; no OS thermal controls or queue mutation. Temperatures in tenths of C. */
final class ThermalPolicy {
    static final String KEY="photo_thermal_mode";
    static final int UNKNOWN_TEMP=Integer.MIN_VALUE;
    enum Mode {
        STANDARD("Standard"), ADAPTIVE("Adaptive"), PERFORMANCE("Performance (limited)");
        final String label; Mode(String label){this.label=label;}
        static Mode parse(String raw){if(raw!=null)for(Mode m:values())if(m.name().equals(raw))return m;return ADAPTIVE;}
    }
    static final class Decision {
        final String pause; final boolean hard; final int chunkDelayMs; final long dirtyScanMs,idleScanMs;
        Decision(String pause,boolean hard,int delay,long dirty,long idle){this.pause=pause;this.hard=hard;chunkDelayMs=delay;dirtyScanMs=dirty;idleScanMs=idle;}
    }
    static boolean knownTemp(int t){return t>=-200&&t<=1000;}
    static boolean knownStatus(int s){return s>=0;}
    private static Decision pause(String reason,boolean hard){return new Decision("Paused: "+reason+". Queue retained; resumes when safe if transfer remains enabled.",hard,0,15000,60000);}
    static Decision evaluate(Mode mode,int status,int temp,int batteryPercent,boolean charging){
        if(mode==null)mode=Mode.ADAPTIVE;
        // Never disable Android protection or the original 43 C battery limit.
        if(status>=4)return pause("Android critical or higher thermal status",true);
        if(knownTemp(temp)&&temp>=430)return pause("battery temperature at least 43 C",true);
        if(!knownStatus(status)&&!knownTemp(temp))return pause("thermal readings unavailable",true);
        if(!charging&&batteryPercent>=0&&batteryPercent<=15)return pause("battery 15% or below",false);
        if(status==3){
            if(mode!=Mode.PERFORMANCE)return pause("Android severe thermal status",false);
            // Only relax the conservative severe-status pause with a plausible, cool battery.
            if(!knownTemp(temp)||temp<100||temp>=410)return pause("severe thermal status; battery reading unsafe or unavailable for Performance",false);
            if(batteryPercent<0)return pause("severe thermal status; battery level unavailable for Performance",false);
            return new Decision(null,false,1000,15000,60000);
        }
        if(mode==Mode.ADAPTIVE&&(status>=2||(knownTemp(temp)&&temp>=400)))return new Decision(null,false,350,15000,60000);
        return new Decision(null,false,0,5000,30000);
    }
    static String statusName(int status){switch(status){case 0:return "None";case 1:return "Light";case 2:return "Moderate";case 3:return "Severe";case 4:return "Critical";case 5:return "Emergency";case 6:return "Shutdown";default:return status>6?"Critical or higher":"Unavailable";}}
}
