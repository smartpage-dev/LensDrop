package app.lensdrop.transfer;
/** Migrate v1 ticket customization without resetting an existing operator layout. */
final class TicketLayoutMigration48 {
    private TicketLayoutMigration48(){}
    static TicketLayout48 from(TicketLayout old){
        TicketLayout48 t=new TicketLayout48();t.photo=old.photo;
        t.set(TicketLayout48.Field.HEADER1,true,TicketLayout48.Align.LEFT,old.header1);
        t.set(TicketLayout48.Field.HEADER2,true,TicketLayout48.Align.LEFT,old.header2);
        if(!old.footer1.equals(TicketLayout.defaults().footer1)){
            t.set(TicketLayout48.Field.UPLOAD,false,TicketLayout48.Align.LEFT,TicketLayout48.Field.UPLOAD.initial);
            t.set(TicketLayout48.Field.FOOTER1,true,TicketLayout48.Align.LEFT,old.footer1);
        }
        t.set(TicketLayout48.Field.FOOTER2,true,TicketLayout48.Align.LEFT,old.footer2);
        t.set(TicketLayout48.Field.FOOTER3,true,TicketLayout48.Align.LEFT,old.footer3);
        return t;
    }
}
