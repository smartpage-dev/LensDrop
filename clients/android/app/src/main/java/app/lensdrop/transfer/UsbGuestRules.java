package app.lensdrop.transfer;

/** Pure validation shared by the private delivery cache, UI and ticket bridge. */
final class UsbGuestRules {
    private UsbGuestRules(){}
    static String uuid(String value){return TicketProtocol.uuid(value);}
    static void link(String scope,String id,String kind,String label,String path){
        uuid(id);if(!"group".equals(kind)&&!"single".equals(kind))throw new IllegalArgumentException("Invalid guest kind");
        if(!label.matches(("group".equals(kind)?"G":"S")+"[0-9]{4,8}|"+("group".equals(kind)?"Group":"Photo")+" [0-9]{4,12}"))throw new IllegalArgumentException("Invalid guest label");
        String[] parts=scope.split("\\|",-1);if(parts.length!=3||parts[1].isEmpty()||parts[2].isEmpty())throw new IllegalArgumentException("Event identity missing");TicketProtocol.guestUrl(parts[0],path);
    }
    static void pinned(String previous,String requested){uuid(requested);if(previous!=null&&!previous.equals(requested))throw new IllegalStateException("Previous assignment is pinned to another guest; review it first.");}
}
