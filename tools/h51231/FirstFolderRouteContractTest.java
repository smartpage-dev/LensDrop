/** Pure policy contract. Not an Android runtime/instrumentation test. */
final class FirstFolderRouteContractTest {
    static int tests;
    static void check(boolean ok,String reason) {
        tests++;
        if(!ok)throw new AssertionError(reason);
    }
    static boolean isSourceSwitch(boolean paired, String savedFolder,
                                  String selectedFolder,boolean samePairing) {
        // Only a previously SAVED folder can be switched.
        return paired && samePairing && !savedFolder.isEmpty()
                && !selectedFolder.equals(savedFolder);
    }
    public static void main(String[] args) {
        check(!isSourceSwitch(true,"","DCIM/Camera/",true),"first paired save");
        check(!isSourceSwitch(true,"DCIM/Camera/","DCIM/Camera/",true),"unchanged folder");
        check(isSourceSwitch(true,"DCIM/Camera/","DCIM/Lumix/",true),"real switch");
        check(!isSourceSwitch(false,"","DCIM/Camera/",false),"unpaired is not switch");
        check(!isSourceSwitch(false,"DCIM/Old/","DCIM/New/",true),"unpaired rejected by outer identity gate");
        check(!isSourceSwitch(true,"DCIM/Old/","DCIM/New/",false),"different pairing uses separate safety gates");
        check(!isSourceSwitch(true,"","DCIM/New/",false),"new event without source");
        check(isSourceSwitch(true,"DCIM/Old/","DCIM/New/",true),"switch still protected");
        System.out.println("PASS "+tests+" pure-Java source-routing contract checks (no Android APK built)");
    }
}
