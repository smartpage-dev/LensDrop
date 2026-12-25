package app.lensdrop.transfer.usb;
/** Timing/intent only. A quiet host is not proof of an empty camera buffer. */
final class GroupSwitch411 {
    static final long QUIET_MS=2500, REQUEST_TIMEOUT_MS=120000;
    static boolean quiet(long changed,long now){return changed>=0&&now>=changed&&now-changed>=QUIET_MS;}
    static final class Request {
        final String target; final long requestedAt;
        Request(String target,long requestedAt){this.target=target;this.requestedAt=requestedAt;}
        boolean expired(long now){return now<requestedAt||now-requestedAt>=REQUEST_TIMEOUT_MS;}
    }
    private GroupSwitch411(){}
}
