package app.lensdrop.transfer;

import android.database.Cursor;
import org.json.JSONObject;

/** Query only the exact scoped delivery target; never use a receiving group or latest global shot. */
final class TicketPhotoSelection {
    static final class Selection {
        final String job,uri,sha;final long size;final boolean group;
        Selection(Cursor c,boolean group){job=c.getString(0);uri=c.getString(1);sha=c.getString(2);size=c.getLong(3);this.group=group;}
        boolean same(Selection s){return s!=null&&job.equals(s.job)&&uri.equals(s.uri)&&group==s.group&&(uri.startsWith(UsbAutoLedger.PREFIX)||(size==s.size&&java.util.Objects.equals(sha,s.sha)));}
    }
    static Selection find(QueueDb q,String scope,String delivery,String url,String pinnedJob)throws Exception{
        TicketProtocol.uuid(delivery);TicketProtocol.validateUrlForScope(scope,url);if(pinnedJob!=null)TicketProtocol.uuid(pinnedJob);
        JSONObject g=new WatchLedger(q).group(scope,delivery);String origin=scope.split("\\|",-1)[0];
        boolean group=g!=null;
        if(group&&(!"open".equals(g.optString("state"))||!url.equals(TicketProtocol.guestUrl(origin,g.getString("guest_path")))))return null;
        String sql="SELECT id,uri,sha,size FROM jobs WHERE scope=? AND is_test=0 AND state NOT IN ('skipped','retired_local','candidate') AND ";
        String path=url.substring(origin.length());
        String[] args;
        if(group){sql+="delivery_id=?";args=pinnedJob==null?new String[]{scope,delivery}:new String[]{scope,delivery,pinnedJob};}
        else{sql+="(id=? OR single_id=?) AND COALESCE(single_path,'/p/'||early_token)=?";args=pinnedJob==null?new String[]{scope,delivery,delivery,path}:new String[]{scope,delivery,delivery,path,pinnedJob};}
        if(pinnedJob!=null)sql+=" AND id=?";
        sql+=" ORDER BY created DESC,id DESC LIMIT "+(group?"1":"2");
        try(Cursor c=q.getReadableDatabase().rawQuery(sql,args)){if(!c.moveToFirst())return null;Selection s=new Selection(c,group);if(!group&&c.moveToNext())return null;return s;}
    }
    private TicketPhotoSelection(){}
}
