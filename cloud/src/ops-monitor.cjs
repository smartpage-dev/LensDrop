'use strict';
// H5.14: unified *observational* health model. An upload receipt is not a camera-card inventory,
// a station receipt is not proof of printed paper, and a stale heartbeat isn't current status.
const fs=require('node:fs'),crypto=require('node:crypto');
const {requireValue:need,id}=require('./store.cjs');
const op=require('./operations.cjs');
const LIMITED_SAMPLES=400;
function migrate(s){s.tx(()=>{s.db.exec(`CREATE TABLE IF NOT EXISTS ops_checkpoints(
 id TEXT PRIMARY KEY,event_id TEXT NOT NULL REFERENCES events(id),
 captured INTEGER NOT NULL, summary_json TEXT NOT NULL, note TEXT NOT NULL DEFAULT '');
 CREATE INDEX IF NOT EXISTS ops_checkpoints_event ON ops_checkpoints(event_id,captured);`);
 if(s.one('PRAGMA user_version').user_version<17)s.db.exec('PRAGMA user_version=17');});}
function age(t,now){return t==null?null:Math.max(0,now-t);}
function status(d,now){if(d.revoked)return 'REVOKED';if(d.admin_archived)return 'ARCHIVED';if(!d.heartbeat_at)return 'NO_HEARTBEAT';return now-d.heartbeat_at<=op.HEARTBEAT_TTL?'RECENT':'STALE';}
function monitor(s,eventId){const e=require('./event-management.cjs').event(s,eventId),at=Date.now();
 const devices=s.all('SELECT id FROM devices WHERE event_id=? AND is_service=0 ORDER BY label',eventId).map(d=>op.deviceSummary(s,d.id,at));
 const photos=s.all("SELECT COALESCE(ingest_source,'android') ingest_source,count(*) n FROM uploads WHERE event_id=? AND state='complete' AND is_test=0 GROUP BY COALESCE(ingest_source,'android')",eventId);
 const sources=Object.fromEntries(photos.map(x=>[x.ingest_source,x.n]));
 const camRows=s.all('SELECT t.id,t.device_id,t.label,t.last_seen,t.revoked,d.label photographer FROM camera_gateway_tokens t JOIN devices d ON d.id=t.device_id WHERE t.event_id=?',eventId);
 const cams=camRows.map(r=>({id:r.id,photographer_id:r.device_id,photographer_label:r.photographer,label:r.label,revoked:!!r.revoked,last_seen:r.last_seen,age_ms:age(r.last_seen,at),connected_recently:!r.revoked&&r.last_seen!=null&&at-r.last_seen<120000}));
 const priv=s.one("SELECT count(*) n,coalesce(sum(acknowledged=0),0) pending FROM camera_inbox WHERE event_id=?",eventId);
 const guest=s.one("SELECT count(*) n,coalesce(sum(moderation='pending'),0) pending,coalesce(sum(moderation='approved'),0) approved,coalesce(sum(moderation='rejected'),0) rejected FROM guest_photo_submissions WHERE event_id=?",eventId);
 const folders=s.one("SELECT count(*) n FROM uploads WHERE event_id=? AND state='receiving' AND is_test=0",eventId).n;
 const invitations=s.one("SELECT count(*) n FROM pairing_invites WHERE event_id=? AND state IN ('open','claimed') AND expires>?",eventId,at).n;
 const control=require('./event-audiences.cjs').describe(s,eventId);
 const prints=require('./print-reliability.cjs').describe(s,eventId);
 const reservations=require('./capacity.cjs').usage(s,eventId),printCache=require('./print-assets.cjs').usage(s,eventId);
 const allUncertain=s.one("SELECT count(*) n FROM print_jobs WHERE event_id=? AND state IN ('submitting','submitted_unconfirmed','outcome_unknown')",eventId).n;
 const byStation=prints.stations.map(st=>{const counts=Object.fromEntries(s.all('SELECT state,count(*) n FROM print_jobs WHERE event_id=? AND station_id=? GROUP BY state',eventId,st.id).map(r=>[r.state,r.n]));const held=st.queue_mode==='rehearsal'&&!st.paused?s.one("SELECT count(*) n FROM print_jobs WHERE event_id=? AND station_id=? AND asset_ready=1 AND submission_irreversible=0 AND state IN ('ready','receiving') AND json_extract(spec,'$.profile_id') NOT GLOB 'pdf-????????????????????????' AND json_extract(spec,'$.profile_id') NOT GLOB 'sim-????????????????????????'",eventId,st.id).n:0;return {...st,queue_mode:st.paused?'paused':st.queue_mode,queue_counts:counts,cloud_physical_held:held};});
 const disk=fs.statfsSync(s.root);const free=disk.bavail*disk.bsize;
 const attention=[];
 for(const d of devices){if(d.revoked||d.admin_archived)continue;
  if(!d.heartbeat_fresh)attention.push({level:'notice',kind:'STALE_PHONE',device_id:d.id,message:'No recent Android heartbeat; source inventory is not current.'});
  if(d.blocked>0)attention.push({level:'warning',kind:'PHONE_BLOCKED',device_id:d.id,message:d.blocked+' phone upload(s) blocked; durable queue remains on that device.'});
  if(d.source_counts_known&&d.heartbeat_fresh&&(d.queued>0||d.pending_assignments>0))attention.push({level:'notice',kind:'PHONE_PENDING',device_id:d.id,message:'Phone reports queued files or pending guest assignment.'});
 }
 if(guest.pending)attention.push({level:'notice',kind:'GUEST_REVIEW',message:guest.pending+' guest photo(s) awaiting moderation.'});
 if(priv.pending)attention.push({level:'notice',kind:'CAMERA_REVIEW',message:priv.pending+' camera photo(s) still unreviewed.'});
 if(allUncertain)attention.push({level:'critical',kind:'PRINT_UNCERTAIN',message:allUncertain+' cloud print state(s) need physical-paper reconciliation.'});
 if(free<1024**3)attention.push({level:'warning',kind:'LOW_DISK',message:'Cloud data filesystem has less than 1GiB free. Verify persistent-storage settings.'});
 const stationed=prints.stations.filter(x=>!x.revoked);
 for(const st of stationed)if(!st.online_recently||st.paused)attention.push({level:'notice',kind:'STATION_UNAVAILABLE',station_id:st.id,message:st.paused?'Print Station is paused.':'Print Station heartbeat stale/unavailable.'});
 return {schema:'lensdrop-h5.14-monitor-v1',event:{id:e.id,name:e.name,lifecycle:e.lifecycle},captured_at:at,
  counts:{photographers:devices.length,phone_recent:devices.filter(d=>d.heartbeat_fresh&&!d.revoked&&!d.admin_archived).length,
   android_cloud_verified:sources.android||0,camera_gateway_cloud_verified:sources.camera_gateway||0,
   receiving_uploads:folders,private_camera_total:priv.n,private_camera_pending:priv.pending,
   guest_submitted:guest.n,guest_moderation_pending:guest.pending,guest_approved:guest.approved,guest_rejected:guest.rejected,
   active_pairing_invitations:invitations,public_album_visible:!!control.album_enabled,public_slideshow_enabled:!!control.slideshow_enabled,
   guest_upload_enabled:!!control.guest_upload_enabled,public_gallery_photos:s.one("SELECT count(*) n FROM photos WHERE event_id=? AND status='live' AND is_test=0",eventId).n,
   slideshow_eligible:s.one("SELECT count(*) n FROM photos WHERE event_id=? AND projector_visible=1 AND status<>'hidden' AND is_test=0",eventId).n},
  photographers:devices.map(d=>({id:d.id,label:d.label,state:status(d,at),last_seen:d.last_seen,heartbeat_at:d.heartbeat_at,heartbeat_age_ms:age(d.heartbeat_at,at),revoked:d.revoked,admin_archived:d.admin_archived,
    source_report_fresh:d.heartbeat_fresh,source_claim:'Android-observed selected folder, NOT camera-card total',source_received:d.source_received,source_uploaded:d.source_uploaded,
    queued:d.queued,blocked:d.blocked,candidates:d.candidates,unassigned_archives:d.unassigned_archives,pending_assignments:d.pending_assignments,
    verified_photos:d.verified_photos,verified_uploads:d.verified_uploads,incomplete_uploads:d.incomplete,
    camera_inbox:s.one('SELECT count(*) n FROM camera_inbox WHERE event_id=? AND device_id=?',eventId,d.id).n,
    selection_accounted_for:d.selection_accounted_for})),
  camera_gateways:cams,stations:byStation,print_states:prints.queue,print_uncertain_count:allUncertain,upload_reservations:reservations,print_cache:printCache,print_operator_attention:prints.operator_attention.map(x=>({id:x.id,state:x.state,updated:x.updated})),
  storage:{free_bytes:free,reserve_bytes:1024**3,source:'host filesystem statfs, not a cloud-backup guarantee'},attention,
  limitations:['Camera/SD-card originals are not audited.','Phone telemetry can be stale; missing does not mean 0 files.',
   'FTPS connection is observed only when a delegated upload reaches this cloud.','Cloud upload or printer report is not proof of physical print output.',
   'Read-only monitoring, no automated deletion or reprinting.','Held count includes only deliverable cloud requests; LAN-only local receipts are shown on the station.','Print attention detail is capped at 100 recent jobs; totals cover the event.']};}
function ref(s){return crypto.createHash('sha256').update(s).digest('hex').slice(0,12);}
function redact(m){return {schema:'lensdrop-h5.14-diagnostics-redacted-v1',captured_at:m.captured_at,event_ref:ref(m.event.id),lifecycle:m.event.lifecycle,counts:m.counts,
 photographers:m.photographers.map(d=>({device_ref:ref(d.id),state:d.state,heartbeat_age_ms:d.heartbeat_age_ms,source_report_fresh:d.source_report_fresh,
  source_received:d.source_received,source_uploaded:d.source_uploaded,queued:d.queued,blocked:d.blocked,candidates:d.candidates,
  pending_assignments:d.pending_assignments,verified_uploads:d.verified_uploads,verified_photos:d.verified_photos,incomplete_uploads:d.incomplete,camera_inbox:d.camera_inbox,selection_accounted_for:d.selection_accounted_for})),
 camera_gateways:m.camera_gateways.map(g=>({gateway_ref:ref(g.id),device_ref:ref(g.photographer_id),revoked:g.revoked,age_ms:g.age_ms,connected_recently:g.connected_recently})),
 stations:m.stations.map(st=>({station_ref:ref(st.id),paused:st.paused,revoked:st.revoked,online_recently:st.online_recently,queue_mode:st.queue_mode,queue_counts:st.queue_counts,cloud_physical_held:st.cloud_physical_held})),upload_reservations:m.upload_reservations,print_cache:m.print_cache,
 print_states:m.print_states,print_uncertain_count:m.print_uncertain_count,attention:m.attention.map(({level,kind})=>({level,kind})),
 free_bytes_rounded_gib:Math.floor(m.storage.free_bytes/1024**3),limits:m.limitations,
 omitted:['Admin Key','device tokens','guest links','QR payloads','photos','file paths','event name','photographer labels','station addresses','full device IDs','print job IDs','camera account passwords']};}
function history(s,eventId){require('./event-management.cjs').event(s,eventId);
 return {event_id:eventId,checkpoints:s.all('SELECT id,captured,note,summary_json FROM ops_checkpoints WHERE event_id=? ORDER BY captured DESC LIMIT 100',eventId).map(({summary_json,...r})=>({...r,summary:JSON.parse(summary_json)}))};}
function checkpoint(s,eventId,b){require('./event-management.cjs').event(s,eventId);
 need(b&&Object.keys(b).every(k=>k==='note')&&typeof b.note==='string'&&b.note.length<=160&&!/[\x00-\x1f]/.test(b.note),400,'invalid_ops_checkpoint_note');
 const at=Date.now(),last=s.one('SELECT captured FROM ops_checkpoints WHERE event_id=? ORDER BY captured DESC LIMIT 1',eventId);
 need(!last||at-last.captured>=60000,429,'ops_checkpoint_limit_one_per_minute');
 const summary=redact(monitor(s,eventId)),item=id();s.tx(()=>{
  s.run('INSERT INTO ops_checkpoints(id,event_id,captured,summary_json,note) VALUES(?,?,?,?,?)',item,eventId,at,JSON.stringify(summary),b.note);
  s.run(`DELETE FROM ops_checkpoints WHERE event_id=? AND id NOT IN (SELECT id FROM ops_checkpoints WHERE event_id=? ORDER BY captured DESC LIMIT ?)`,eventId,eventId,LIMITED_SAMPLES);
 });return {id:item,captured:at,note:b.note,summary,immutable:true};}
module.exports={migrate,monitor,redact,history,checkpoint};
