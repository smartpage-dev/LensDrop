package app.lensdrop.transfer;

/** Privacy-safe classification, not a diagnosis of radio interference. */
final class TicketConnection491 {
    enum Stage { NOT_STARTED, VALIDATE, ADAPTER, BOND, SOCKET, CONNECT, CONNECTED }
    enum Reason { NONE, BLUETOOTH_UNAVAILABLE, NOT_PAIRED, PERMISSION, BAD_ADDRESS, SOCKET_IO, CONNECT_IO, CONNECT_TIMEOUT, CANCELLED, OTHER }
    static boolean retryable(Reason r){return r==Reason.CONNECT_IO||r==Reason.CONNECT_TIMEOUT||r==Reason.SOCKET_IO||r==Reason.BLUETOOTH_UNAVAILABLE||r==Reason.NOT_PAIRED||r==Reason.PERMISSION;}
    static boolean retryAllowed(boolean claimed,boolean recorded,boolean writeAttempted,long bytes,Reason reason){return claimed&&recorded&&!writeAttempted&&bytes==0&&retryable(reason);}
    static String guidance(Reason r){switch(r){
        case BLUETOOTH_UNAVAILABLE:return "Enable Bluetooth and wake the selected printer.";
        case NOT_PAIRED:return "Pair the selected printer in Android Settings.";
        case PERMISSION:return "Check Nearby devices permission.";
        case BAD_ADDRESS:return "Select your paired printer again.";
        case SOCKET_IO:case CONNECT_IO:case CONNECT_TIMEOUT:return "Wake the printer, check battery/range and disconnect other printer clients. Test connection before retrying.";
        case CANCELLED:return "Connection cancelled or context changed.";
        default:return "Check printer, permission and saved guest context.";
    }}
    private TicketConnection491(){}
}
