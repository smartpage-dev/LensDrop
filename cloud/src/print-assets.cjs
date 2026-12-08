'use strict';
// Private print-cache lifecycle. Metadata/dedup records are never removed here.
const fs=require('node:fs'),fsp=require('node:fs/promises');
const {requireValue:need,syncDir}=require('./store.cjs');
const SAFE=['simulated','operator_confirmed','cancelled'];
const RETAIN_MS=24*3600000;
const SENT=['submitted_unconfirmed','outcome_unknown'];
function archiveSource(s,r){const j=JSON.parse(r.spec);return s.one('SELECT p.id,p.size,p.sha256 FROM print_photo_links l JOIN photos p ON p.id=l.photo_id WHERE l.job_id=? AND p.event_id=? AND p.size=? AND p.sha256=?',r.id,r.event_id,j.bytes,j.sha256);}
async function eligible(s,r,at){if(!r||!r.asset_reserved)return false;if(SAFE.includes(r.state)&&(r.asset_cleanup==='pending'||r.terminal_at>0&&r.terminal_at<=at-RETAIN_MS||r.station_verified_at>0))return true;
 if(!SENT.includes(r.state)||!r.station_verified_at||!r.submission_irreversible)return false;
 // Only release an uncertain job's secondary copy if the original still exists and is verified.
 // A pending tombstone remains resumable even if the process crashed after unlink.
 const original=archiveSource(s,r);if(!original)return false;try{const f=s.file('originals',original.id+'.jpg');return (await fsp.stat(f)).size===original.size&&await require('./onboarding-print.cjs').fileHash(f)===original.sha256;}catch{return false;}}

const LIMITS={event:2*1024**3,device:512*1024**2,global:8*1024**3};
function migrate(s){
 const names=new Set(s.all('PRAGMA table_info(print_jobs)').map(x=>x.name));
 if(names.has('asset_reserved'))return;
 s.tx(()=>{
  s.db.exec("ALTER TABLE print_jobs ADD COLUMN asset_reserved INTEGER NOT NULL DEFAULT 0; ALTER TABLE print_jobs ADD COLUMN asset_cleanup TEXT NOT NULL DEFAULT 'none'; ALTER TABLE print_jobs ADD COLUMN terminal_at INTEGER NOT NULL DEFAULT 0;");
  for(const r of s.all('SELECT * FROM print_jobs')){
   const present=fs.existsSync(s.file('print-assets',r.id+'.part'));
   // Unknown legacy in-flight reservations are conservatively kept. Terminal LAN-only records cost zero.
   const reserve=present||r.asset_ready||['awaiting_file','receiving','ready'].includes(r.state);
   s.run('UPDATE print_jobs SET asset_reserved=?,terminal_at=? WHERE id=?',reserve?JSON.parse(r.spec).bytes:0,SAFE.includes(r.state)?r.updated:0,r.id);
  }
 });
}
function usage(s,eventId){return {reserved_or_retained_bytes:s.one('SELECT coalesce(sum(asset_reserved),0) n FROM print_jobs WHERE event_id=?',eventId).n,event_limit_bytes:LIMITS.event,device_limit_bytes:LIMITS.device,global_limit_bytes:LIMITS.global,retention_hours:24,cleanup_pending:s.one("SELECT count(*) n FROM print_jobs WHERE event_id=? AND asset_cleanup='pending'",eventId).n};}
// Call inside a write transaction, before opening/resuming an asset.
function reserve(s,row){
 if(row.asset_reserved>0||!['awaiting_file','receiving'].includes(row.state))return;
 need(row.asset_cleanup==='none',409,'print_asset_closed');
 const j=JSON.parse(row.spec),lim=s.printStorageLimits||LIMITS;
 for(const [key,where,args] of [['event','event_id=?',[j.event_id]],['device','device_id=?',[j.device_id]],['global','1=1',[]]])
  need(s.one('SELECT coalesce(sum(asset_reserved),0) n FROM print_jobs WHERE '+where,...args).n+j.bytes<=lim[key],507,'print_storage_quota');
 s.run('UPDATE print_jobs SET asset_reserved=? WHERE id=?',j.bytes,row.id);
}
async function cleanup(s,locked,{eventId=null,at=Date.now(),afterMark=null}={}){
 // Durable pending tombstone precedes unlink; reserved bytes are released only after unlink+directory sync.
 const rows=s.all("SELECT * FROM print_jobs WHERE asset_reserved>0 AND ((state IN ('simulated','operator_confirmed','cancelled') AND (asset_cleanup='pending' OR station_verified_at>0 OR (terminal_at>0 AND terminal_at<=?))) OR (state IN ('submitted_unconfirmed','outcome_unknown') AND station_verified_at>0 AND submission_irreversible=1 AND EXISTS(SELECT 1 FROM print_photo_links l WHERE l.job_id=print_jobs.id)))"+(eventId?' AND event_id=?':'')+" ORDER BY CASE WHEN asset_cleanup='pending' THEN 0 ELSE 1 END,updated LIMIT 64",at-RETAIN_MS,...(eventId?[eventId]:[]));
 let removed=0,deferred=0;
 for(const r of rows){if(removed>=8)break;try{await locked('print:'+r.id,async()=>{
  const x=s.one('SELECT * FROM print_jobs WHERE id=?',r.id);
  if(!await eligible(s,x,at))return;
  s.run("UPDATE print_jobs SET asset_cleanup='pending' WHERE id=?",x.id);
  if(afterMark)await afterMark(x); // dependency-injected failure boundary for offline regression tests only
  await fsp.rm(s.file('print-assets',x.id+'.part'),{force:true});await fsp.rm(s.file('print-assets',x.id+'.copying'),{force:true});syncDir(s.file('','print-assets'));
  s.run("UPDATE print_jobs SET asset_reserved=0,asset_ready=0,offset=0,asset_cleanup='purged' WHERE id=? AND asset_cleanup='pending'",x.id);removed++;
 });}catch(e){if(afterMark)throw e;deferred++;}}
 return {removed,deferred,ledger_retained:true,retention_hours:24};
}
module.exports={migrate,usage,reserve,cleanup,LIMITS,RETAIN_MS};
