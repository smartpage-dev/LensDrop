package app.lensdrop.transfer.usb;

public final class UsbThermalPolicyTest {
    private static int n;
    private static void ok(boolean b,String label){if(!b)throw new AssertionError(label);n++;}
    public static void main(String[] args){
        var off=UsbThermalPolicy.Mode.EXTRA_OFF;var adaptive=UsbThermalPolicy.Mode.ADAPTIVE;var conservative=UsbThermalPolicy.Mode.CONSERVATIVE;var none=UsbThermalPolicy.Reason.NONE;
        ok(UsbThermalPolicy.Mode.parse(null)==off,"new install default extra off");
        ok(UsbThermalPolicy.Mode.parse("")==off,"empty default extra off");
        ok(UsbThermalPolicy.Mode.parse("INVALID")==conservative,"invalid profile fails conservative");
        for(var m:UsbThermalPolicy.Mode.values()){
            ok(UsbThermalPolicy.Mode.parse(m.name())==m,"persistent preference");
            for(int status=0;status<=1;status++){var d=UsbThermalPolicy.evaluate(m,status,340,60,false);ok(d.camera==none&&d.media==none&&d.thumbnails&&d.gapMs==0,"cool path");}
            for(int status=3;status<=8;status++){var d=UsbThermalPolicy.evaluate(m,status,367,62,true);ok(d.camera==UsbThermalPolicy.Reason.SEVERE&&d.media==d.camera&&!d.thumbnails,"severe not bypassed");}
            for(int status=-1;status<=2;status++){var d=UsbThermalPolicy.evaluate(m,status,430,100,true);ok(d.camera==UsbThermalPolicy.Reason.HOT_BATTERY&&d.media==d.camera&&!d.thumbnails,"battery ceiling");}
            var d=UsbThermalPolicy.evaluate(m,-1,Integer.MIN_VALUE,62,false);ok(d.camera==UsbThermalPolicy.Reason.UNKNOWN&&d.media==d.camera,"unavailable sensors");
            d=UsbThermalPolicy.evaluate(m,0,350,15,false);ok(d.camera==UsbThermalPolicy.Reason.LOW_BATTERY&&d.media==d.camera,"low battery");
            d=UsbThermalPolicy.evaluate(m,0,350,15,true);ok(d.camera==none&&d.media==none,"charging low battery retains prior policy");
            for(int status=0;status<=2;status++)for(int temp:new int[]{340,400,429}){
                d=UsbThermalPolicy.evaluate(m,status,temp,62,true);boolean warm=status==2||temp>=400;
                ok(d.camera==none,"camera moderate/warm allowed");
                ok((d.media==UsbThermalPolicy.Reason.WARM_MEDIA)==(warm&&m==conservative),"early media pause optional");
                ok(d.gapMs==(warm&&m==adaptive?1000:0),"adaptive pace only while warm");
                ok(d.thumbnails==(!warm||m==off),"thumbnail policy");
            }
            d=UsbThermalPolicy.evaluate(m,0,360,62,true);ok(d.camera==none&&d.media==none&&d.gapMs==0,"automatic cool recovery");
        }
        System.out.println("PASS USB thermal policy: "+n+" assertions (pure JVM; no Android device thermal simulation)");
    }
}
