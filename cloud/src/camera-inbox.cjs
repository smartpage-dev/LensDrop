'use strict';
// H5.13: a camera credential is NEVER a Cloud device or Admin credential.
// The LAN FTPS gateway uploads with a dedicated photographer device identity.
const crypto=require('node:crypto');
const {requireValue:need,digest}=require('./store.cjs');
function migrate(s){s.tx(()=>{
 const cols=new Set(s.all('PRAGMA table_info(uploads)').map(x=>x.name));
 if(!cols.has('ingest_source'))s.db.exec("ALTER TABLE uploads ADD COLUMN ingest_source TEXT NOT NULL DEFAULT 'android' CHECK(ingest_source IN('android','camera_gateway'))");
 s.db.exec(`CREATE TABLE IF NOT EXISTS camera_inbox(
  photo_id TEXT PRIMARY KEY REFERENCES photos(id),event_id TEXT NOT NULL REFERENCES events(id),
  device_id TEXT NOT NULL REFERENCES devices(id),created INTEGER NOT NULL,
  acknowledged INTEGER NOT NULL DEFAULT 0 CHECK(acknowledged IN(0,1)),
  acknowledged_at INTEGER);
  CREATE INDEX IF NOT EXISTS camera_inbox_owner ON camera_inbox(event_id,device_id,created);
  CREATE TABLE IF NOT EXISTS camera_gateway_tokens(id TEXT PRIMARY KEY,event_id TEXT NOT NULL REFERENCES events(id),
   device_id TEXT NOT NULL REFERENCES devices(id),label TEXT NOT NULL,token_hash TEXT NOT NULL UNIQUE,
   created INTEGER NOT NULL,revoked INTEGER NOT NULL DEFAULT 0,last_seen INTEGER);
  CREATE INDEX IF NOT EXISTS gateway_tokens_scope ON camera_gateway_tokens(event_id,device_id,revoked);`);
 if(s.one('PRAGMA user_version').user_version<12)s.db.exec('PRAGMA user_version=12');
});}
function source(b){need(b.ingest_source===undefined||b.ingest_source==='android'||b.ingest_source==='camera_gateway',400,'invalid_ingest_source');
 if(b.ingest_source==='camera_gateway')need(b.archive_private===true&&!b.is_test&&!b.delivery_id,400,'camera_must_be_private_unassigned');
 return b.ingest_source||'android';}
function record(s,u,photoId){if(u.ingest_source==='camera_gateway')s.run('INSERT OR IGNORE INTO camera_inbox(photo_id,event_id,device_id,created) VALUES(?,?,?,?)',photoId,u.event_id,u.device_id,Date.now());}
function list(s,eventId,deviceId,limit=100){need(Number.isSafeInteger(limit)&&limit>0&&limit<=200,400,'invalid_camera_inbox_limit');
 const rows=s.all(`SELECT i.photo_id,i.created,i.acknowledged,p.filename,p.status,p.projector_visible,p.size,p.width,p.height,
  p.device_id, d.label AS photographer FROM camera_inbox i JOIN photos p ON p.id=i.photo_id JOIN devices d ON d.id=i.device_id
  WHERE i.event_id=? AND (? IS NULL OR i.device_id=?) ORDER BY i.created DESC LIMIT ?`,eventId,deviceId,deviceId,limit);
 return {event_id:eventId,photographer_id:deviceId||null,photos:rows.map(r=>({...r,acknowledged:!!r.acknowledged})),count:s.one('SELECT count(*) n FROM camera_inbox WHERE event_id=? AND (? IS NULL OR device_id=?)',eventId,deviceId,deviceId).n,
  note:'Private photographer inbox: no automatic guest assignment, event gallery or slideshow publication.'};}
function acknowledge(s,photoId,owner){const p=s.one('SELECT * FROM camera_inbox WHERE photo_id=?',photoId);
 need(p&&p.event_id===owner.event_id&&(owner.admin||p.device_id===owner.id),404,'camera_photo_not_found');
 s.run('UPDATE camera_inbox SET acknowledged=1,acknowledged_at=? WHERE photo_id=?',Date.now(),photoId);
 return {photo_id:photoId,acknowledged:true,guest_assignment_unchanged:true};}
function createToken(s,devId,body){need(body&&typeof body.label==='string'&&body.label.trim().length>0&&body.label.length<=80,400,'camera_gateway_label_required');
 const d=s.one('SELECT * FROM devices WHERE id=? AND is_service=0 AND revoked=0 AND admin_archived=0',devId);
 need(d,404,'photographer_not_found');require('./event-management.cjs').active(s,d.event_id);
 const secret=crypto.randomBytes(32).toString('base64url'),id=crypto.randomUUID();
 s.run('INSERT INTO camera_gateway_tokens(id,event_id,device_id,label,token_hash,created) VALUES(?,?,?,?,?,?)',id,d.event_id,d.id,body.label.trim(),digest(secret),Date.now());
 return {token_id:id,event_id:d.event_id,device_id:d.id,token:secret,scope:'camera_upload_only',note:'One-time token for the LAN gateway; photographer phone pairing and token are unchanged.'};}
function gatewayAuth(s,digestToken){return s.one('SELECT * FROM camera_gateway_tokens WHERE token_hash=? AND revoked=0',digestToken);}
function tokens(s,devId){need(s.one('SELECT id FROM devices WHERE id=? AND is_service=0',devId),404,'photographer_not_found');
 return s.all('SELECT id,event_id,device_id,label,created,revoked,last_seen FROM camera_gateway_tokens WHERE device_id=? ORDER BY created DESC',devId).map(x=>({...x,revoked:!!x.revoked}));}
function revoke(s,id){const r=s.run('UPDATE camera_gateway_tokens SET revoked=1 WHERE id=?',id);need(r.changes,404,'camera_gateway_token_not_found');return {revoked:true,token_id:id,phone_identity_unchanged:true};}
module.exports={migrate,source,record,list,acknowledge,createToken,gatewayAuth,tokens,revoke};
