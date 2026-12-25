package app.lensdrop.transfer;

import android.content.*;import android.database.Cursor;import android.database.sqlite.*;import org.json.*;

final class PrintQueue extends SQLiteOpenHelper {
    PrintQueue(Context context){super(context,"lensdrop-prints.sqlite",null,4);setWriteAheadLoggingEnabled(true);}
    public void onConfigure(SQLiteDatabase db){db.execSQL("PRAGMA synchronous=FULL");}
    public void onCreate(SQLiteDatabase db){db.execSQL("CREATE TABLE jobs(id TEXT PRIMARY KEY,scope TEXT NOT NULL,spec TEXT NOT NULL,path TEXT NOT NULL,mode TEXT NOT NULL,state TEXT NOT NULL DEFAULT 'queued',remote_state TEXT NOT NULL DEFAULT '',error TEXT NOT NULL DEFAULT '',next_try INTEGER NOT NULL DEFAULT 0,attempts INTEGER NOT NULL DEFAULT 0,created INTEGER NOT NULL)");createRecovery(db);db.execSQL("ALTER TABLE jobs ADD COLUMN archive_job_id TEXT");db.execSQL("ALTER TABLE jobs ADD COLUMN route_locked TEXT NOT NULL DEFAULT ''");}
    public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){if(oldVersion<1||newVersion!=4)throw new IllegalStateException("Unsupported print queue migration");if(oldVersion<2)createRecovery(db);if(oldVersion<3)db.execSQL("ALTER TABLE jobs ADD COLUMN archive_job_id TEXT");if(oldVersion<4){db.execSQL("ALTER TABLE jobs ADD COLUMN route_locked TEXT NOT NULL DEFAULT ''");
        // A pre-v4 hybrid request could already exist remotely even if its last local state was queued.
        // Never guess a route for those retained jobs. Keep original state, receipt, file and identity.
        db.execSQL("UPDATE jobs SET route_locked=CASE mode WHEN 'local' THEN 'lan' WHEN 'cloud' THEN 'cloud' ELSE 'review' END WHERE state NOT IN ('done','cancelled','retired_local')");
    }}
    private static void createRecovery(SQLiteDatabase db){db.execSQL("CREATE TABLE recovery_audit(id TEXT PRIMARY KEY,scope TEXT NOT NULL,job_id TEXT NOT NULL,action TEXT NOT NULL,previous_state TEXT NOT NULL,at INTEGER NOT NULL,detail TEXT NOT NULL)");}
    void add(String scope,JSONObject spec,String path,String mode)throws Exception{add(scope,spec,path,mode,null);}
    void add(String scope,JSONObject spec,String path,String mode,String archiveId)throws Exception{ContentValues v=new ContentValues();v.put("id",spec.getString("id"));v.put("scope",scope);v.put("spec",spec.toString());v.put("path",path);v.put("mode",mode);v.put("created",System.currentTimeMillis());if(archiveId!=null)v.put("archive_job_id",archiveId);getWritableDatabase().insertOrThrow("jobs",null,v);}
    JSONObject row(Cursor c)throws Exception{JSONObject x=new JSONObject();for(String k:new String[]{"id","scope","spec","path","mode","state","remote_state","error","archive_job_id","route_locked"})x.put(k,c.getString(c.getColumnIndexOrThrow(k)));x.put("next_try",c.getLong(c.getColumnIndexOrThrow("next_try")));x.put("attempts",c.getInt(c.getColumnIndexOrThrow("attempts")));return x;}
    JSONObject next(String scope)throws Exception{try(Cursor c=getReadableDatabase().rawQuery("SELECT * FROM jobs WHERE scope=? AND state IN ('queued','accepted') AND next_try<=? ORDER BY created LIMIT 1",new String[]{scope,Long.toString(System.currentTimeMillis())})){return c.moveToFirst()?row(c):null;}}
    boolean hasPending(){try(Cursor c=getReadableDatabase().rawQuery("SELECT 1 FROM jobs WHERE state NOT IN ('done','cancelled','retired_local') LIMIT 1",null)){return c.moveToFirst();}}
    JSONArray list()throws Exception{JSONArray a=new JSONArray();try(Cursor c=getReadableDatabase().rawQuery("SELECT * FROM jobs ORDER BY created DESC LIMIT 100",null)){while(c.moveToNext())a.put(row(c));}return a;}
    JSONArray history(String scope,int offset)throws Exception{JSONArray a=new JSONArray();try(Cursor c=getReadableDatabase().rawQuery("SELECT * FROM jobs WHERE scope=? ORDER BY created DESC,id LIMIT 50 OFFSET ?",new String[]{scope,Integer.toString(offset)})){while(c.moveToNext())a.put(row(c));}return a;}
    void update(String id,String state,String remote,String error,long delay,boolean retry){getWritableDatabase().execSQL("UPDATE jobs SET state=?,remote_state=?,error=?,next_try=?,attempts=attempts+? WHERE id=? AND state<>'retired_local'",new Object[]{state,remote,error,System.currentTimeMillis()+delay,retry?1:0,id});}
    /** Atomically pin a job to its first write-capable route. Cloud fallback is
     * forbidden after a LAN job may have been created. Existing IDs and history survive. */
    void lockRoute(String jobId,String route){
        if(!"lan".equals(route)&&!"cloud".equals(route))throw new IllegalArgumentException("invalid_print_route");
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();try{
            try(Cursor c=db.rawQuery("SELECT route_locked FROM jobs WHERE id=?",new String[]{jobId})){
                if(!c.moveToFirst())throw new IllegalStateException("print_job_missing");
                String old=c.getString(0);if(old!=null&&!old.isEmpty()&&!old.equals(route))throw new IllegalStateException("print_route_committed_no_fallback");
            }
            db.execSQL("UPDATE jobs SET route_locked=? WHERE id=? AND route_locked=''",new Object[]{route,jobId});
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    String route(String id){try(Cursor c=getReadableDatabase().rawQuery("SELECT route_locked FROM jobs WHERE id=?",new String[]{id})){return c.moveToFirst()?c.getString(0):"";}}
    void resumeBlocked(){getWritableDatabase().execSQL("UPDATE jobs SET state='queued',next_try=0,error='' WHERE state='blocked' AND error IN ('print_grant_expired_or_invalid','printing_not_authorized','device_revoked','station_token_invalid_or_revoked')");}
}
