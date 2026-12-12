package app.lensdrop.transfer.usb;

import static app.lensdrop.transfer.usb.UsbCameraCompatibility.*;

public class UsbCameraCompatibilityTest {
    static int n;
    static void check(boolean value,String text){if(!value)throw new AssertionError(text);n++;}
    public static void main(String[] args){
        check(discover(0x04da,6),"Panasonic still image");
        check(!discover(0x04da,8),"not mass storage");check(!discover(0x1234,6),"foreign vendor");
        check(profile(0x04da,0x2382,0x1c,"DC-S9")==Profile.S9,"S9 preserved");
        check(profile(0x04da,0x2383,0x1c,"DC-S9")==Profile.UNRECOGNIZED,"unverified S9 PID");
        check(profile(0x04da,0xabcd,0x1c,"DC-S5M2X")==Profile.S5IIX,"S5IIX new PID");
        check(profile(0x04da,0xabcd,0x1c,"DC-S1M2ES")==Profile.S1IIE,"S1IIE new PID");
        check(profile(0x04da,0xabcd,0x1c,"dc-s1m2e")==Profile.S1IIE,"S1IIE alias hypothesis");
        check(profile(0x04da,0x2382,0,"DC-S5M2X")==Profile.UNRECOGNIZED,"vendor extension required");
        check(profile(1,0x2382,0x1c,"DC-S5M2X")==Profile.UNRECOGNIZED,"foreign USB vendor");
        check(profile(0x04da,0x2382,0x1c,"DC-S5M2")==Profile.UNRECOGNIZED,"other models diagnostic only");
        check(profile(0x04da,0x2382,0x1c,null)==Profile.UNRECOGNIZED,"missing model");
        int[] ops={0x1002,0x1003,0x1004,0x1008,0x1009},events={0xc108},stores={0x10000};
        check(acquisitionIssue(Profile.S9,false,false,null,null,null).isEmpty(),"S9 existing path");
        for(Profile p:new Profile[]{Profile.S5IIX,Profile.S1IIE}){
            check(acquisitionIssue(p,false,true,ops,events,stores).isEmpty()==(p==Profile.S5IIX),"S5IIX enabled; S1IIE explicit opt-in");
            check(!acquisitionIssue(p,true,false,ops,events,stores).isEmpty(),"interrupt required");
            check(!acquisitionIssue(p,true,true,new int[]{0x1002,0x1004},events,stores).isEmpty(),"read and close operations required");
            check(!acquisitionIssue(p,true,true,ops,new int[]{0x4002,0xc109},stores).isEmpty(),"no guessed event mapping");
            check(!acquisitionIssue(p,true,true,ops,events,null).isEmpty(),"storage read failure");
            check(!acquisitionIssue(p,true,true,ops,events,new int[0]).isEmpty(),"empty storage");
            check(acquisitionIssue(p,true,true,ops,events,stores).isEmpty(),"provisional pass");
            check(acquisitionIssue(p,true,true,ops,events,new int[]{1,2}).isEmpty(),"multiple reported stores allowed");
        }
        check(!acquisitionIssue(Profile.UNRECOGNIZED,true,true,ops,events,stores).isEmpty(),"unknown camera blocked");
        check(descriptorText("a\nb\t").equals("a?b?"),"control sanitization");
        check(descriptorText("x".repeat(80)).length()==64,"bounded descriptor");
        System.out.println("PASS "+n+" camera compatibility policy assertions");
    }
}
