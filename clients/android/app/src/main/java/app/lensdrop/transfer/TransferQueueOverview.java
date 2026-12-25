package app.lensdrop.transfer;
import android.content.Context;
import android.database.Cursor;
import app.lensdrop.transfer.usb.UsbSavedWork;
import java.util.*;

/** Selected-event, best-effort snapshot. No mutation, guest URL or credentials. */
final class TransferQueueOverview {
    static final class Row {final String name,source,state,error;final long bytes,offset,when,next;Row(String n,String s,String t,String e,long b,long o,long w,long x){name=n;source=s;state=t;error=e==null?"":e;bytes=b;offset=o;when=w;next=x;}}
    final List<Row> rows=new ArrayList<>();long received,uploaded,pending,attention,local,usbKnownRemaining;boolean partial;
    private void add(Row r,String filter){received++;if("Uploaded".equals(r.state))uploaded++;else if(TransferState.pending(r.state)){pending++;if("Attention".equals(r.state))attention++;}else local++;
        if("All".equals(filter)||"Pending".equals(filter)&&TransferState.pending(r.state)||"Uploaded".equals(filter)&&"Uploaded".equals(r.state)){
            rows.add(r);if(rows.size()>240){rows.sort(Comparator.comparingLong((Row x)->x.when).reversed());rows.subList(120,rows.size()).clear();}}}
    static TransferQueueOverview read(Context context,String scope,String filter)throws Exception{TransferQueueOverview out=new TransferQueueOverview();if(scope.isEmpty())return out;Set<String> admitted=new HashSet<>();
        try(QueueDb q=new QueueDb(context);Cursor c=q.getReadableDatabase().rawQuery("SELECT id,uri,name,state,size,offset,created,next_try,error,early_token,early_registered,early_next,delivery_id,delivery_synced,delivery_next FROM jobs WHERE scope=? AND is_test=0 ORDER BY created DESC,id DESC",new String[]{scope})){
            while(c.moveToNext()){String uri=c.getString(1),state=c.getString(3);boolean usb=uri!=null&&uri.startsWith("lensdrop-usb://capture/");if(usb){admitted.add(c.getString(0));if(("queued".equals(state)||"uploading".equals(state)||"retry".equals(state))&&c.getLong(5)>=0&&c.getLong(4)>c.getLong(5)){long n=c.getLong(4)-c.getLong(5);out.usbKnownRemaining=out.usbKnownRemaining>Long.MAX_VALUE-n?Long.MAX_VALUE:out.usbKnownRemaining+n;}}boolean group=!c.isNull(12),early=!c.isNull(9),verify=c.getInt(10)==2;boolean membership=group&&c.getInt(13)==0;boolean parked=early&&!verify&&c.getLong(11)==Long.MAX_VALUE||membership&&c.getLong(14)==Long.MAX_VALUE;
                String label=TransferState.classify(state,early,verify,membership,parked);String source=usb?group?"USB Group":"USB Single":uri!=null&&uri.startsWith("lensdrop-print:")?"Print archive":"Watch Folder / SAF";
                // Non-USB legacy links may use registered=1 after completion, so do not invent an unimplemented verification stage.
                if(!usb&&"QR verification".equals(label))label=membership?"Guest membership":"Uploaded";
                out.add(new Row(c.getString(2),source,label,c.getString(8),c.getLong(4),c.getLong(5),c.getLong(6),c.getLong(7)),filter);}}
        try{for(UsbSavedWork.LocalRow row:UsbSavedWork.localRows(context,scope,admitted))out.add(new Row(row.name,row.mode,TransferState.classify(row.state,false,true,false,false),row.error,row.size,-1,row.time,row.next),filter);}catch(Exception e){out.partial=true;}
        out.rows.sort(Comparator.comparingLong((Row x)->x.when).reversed());if(out.rows.size()>120)out.rows.subList(120,out.rows.size()).clear();return out;
    }
    String summary(){return received+" records · "+uploaded+" upload complete · "+pending+" pending · "+attention+" attention · "+local+" local/excluded"+(partial?" · partial USB registry":"");}
}
