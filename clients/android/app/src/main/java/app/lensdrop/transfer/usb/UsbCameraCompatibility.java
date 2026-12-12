package app.lensdrop.transfer.usb;

import java.util.Locale;

/** S9 and field-tested S5IIX profiles; S1IIE remains opt-in. USB PID alone is not camera identity. */
final class UsbCameraCompatibility {
    enum Profile { S9, S5IIX, S1IIE, UNRECOGNIZED }
    static final int PANASONIC=0x04da, S9_PID=0x2382, PTP_VENDOR=0x1c;
    static boolean discover(int vid,int interfaceClass){return vid==PANASONIC&&interfaceClass==6;}
    static Profile profile(int vid,int pid,int vendor,String model){
        if(vid!=PANASONIC||vendor!=PTP_VENDOR||model==null)return Profile.UNRECOGNIZED;
        switch(model.trim().toUpperCase(Locale.ROOT)){
            case "DC-S9":return pid==S9_PID?Profile.S9:Profile.UNRECOGNIZED;
            case "DC-S5M2X":return Profile.S5IIX;
            case "DC-S1M2ES":case "DC-S1M2E":return Profile.S1IIE;
            default:return Profile.UNRECOGNIZED;
        }
    }
    static boolean has(int[] values,int code){if(values!=null)for(int value:values)if(value==code)return true;return false;}
    // Do not broaden the validated acquisition event semantics. Other codes require R&D.
    static String acquisitionIssue(Profile p,boolean optIn,boolean interrupt,int[] operations,int[] events,int[] stores){
        if(p==Profile.UNRECOGNIZED)return "Unrecognized camera profile; diagnostic only";
        if(p==Profile.S9)return ""; // Keep the established S9 path; existing runtime checks still apply.
        if(p==Profile.S1IIE&&!optIn)return "Enable experimental S1IIE acquisition in Advanced settings";
        if(!interrupt)return "No interrupt IN endpoint";
        for(int op:new int[]{0x1002,0x1003,0x1004,0x1008,0x1009})if(!has(operations,op))return String.format(Locale.ROOT,"Required operation %04x not advertised",op);
        if(!has(events,0xc108))return "Required Panasonic C108 photo event not advertised; diagnostic only";
        if(stores==null||stores.length==0)return "No readable storage IDs";
        return "";
    }
    static String descriptorText(String s){if(s==null)return "unknown";String clean=s.replaceAll("[^A-Za-z0-9 ._+()/-]","?");return clean.substring(0,Math.min(64,clean.length()));}
}
