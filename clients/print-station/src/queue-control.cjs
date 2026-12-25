'use strict';
const P=require('./print-protocol.cjs');
function migrate(ledger){ledger.db.exec(`CREATE TABLE IF NOT EXISTS remote_control_receipts(id TEXT PRIMARY KEY,station_id TEXT NOT NULL,result TEXT NOT NULL); CREATE TABLE IF NOT EXISTS remote_control_holds(station_id TEXT PRIMARY KEY); CREATE TABLE IF NOT EXISTS remote_control_quarantine(job_id TEXT PRIMARY KEY,reason TEXT NOT NULL);`);}
function enforceHold(ledger,station){ledger.db.prepare('INSERT OR IGNORE INTO remote_control_holds VALUES(?)').run(station);}
function quarantined(ledger,job){return ledger.db.prepare('SELECT reason FROM remote_control_quarantine WHERE job_id=?').get(job)?.reason||null;}
function held(ledger,station){return !!station&&!!ledger.db.prepare('SELECT station_id FROM remote_control_holds WHERE station_id=?').get(station);}
// Synchronous transaction: the durable receipt and local state change survive lost acknowledgements.
function apply(ledger,cmd,scope){P.check(P.UUID.test(cmd.id||'')&&cmd.station_id===scope.station_id&&cmd.event_id===scope.event_id,'queue_command_scope_mismatch',409);
 const existing=ledger.db.prepare('SELECT * FROM remote_control_receipts WHERE id=?').get(cmd.id);if(existing){P.check(existing.station_id===scope.station_id,'queue_command_scope_mismatch',409);return JSON.parse(existing.result);}
 let result;ledger.db.exec('BEGIN IMMEDIATE');try{
 if(cmd.kind==='pause'){ledger.db.prepare('INSERT OR IGNORE INTO remote_control_holds VALUES(?)').run(scope.station_id);result={id:cmd.id,result:'paused'};}
 else if(cmd.kind==='release_hold'){ledger.db.prepare('DELETE FROM remote_control_holds WHERE station_id=?').run(scope.station_id);result={id:cmd.id,result:'hold_released'};}
 else if(cmd.kind==='cancel'){
  const j=P.job(cmd.job);P.check(j.id===cmd.job_id&&j.station_id===scope.station_id&&j.event_id===scope.event_id,'queue_command_scope_mismatch',409);let r=ledger.get(j.id),reason;
  if(r&&r.spec_hash!==P.fingerprint(j))reason='identity_conflict';
  else if(!r&&cmd.report_revision>0)reason='local_history_missing';
  else if(!['awaiting_file','receiving','ready','failed_before_submit','authorization_expired','cancelled'].includes(cmd.cloud_state))reason='too_late';
  else if(r&&!['receiving','ready','failed_before_submit','authorization_expired','cancelled'].includes(r.state))reason='too_late';
  if(reason){if(['local_history_missing','identity_conflict'].includes(reason)){enforceHold(ledger,scope.station_id);ledger.db.prepare('INSERT OR IGNORE INTO remote_control_quarantine VALUES(?,?)').run(j.id,reason);}result={id:cmd.id,result:reason};}else{
   if(!r){const at=Date.now();ledger.db.prepare('INSERT INTO jobs(id,spec,spec_hash,profile,state,expires,created,updated) VALUES(?,?,?,?,?,?,?,?)').run(j.id,JSON.stringify(j),P.fingerprint(j),JSON.stringify({id:j.profile_id,revision:j.profile_revision,simulation:true,explicit_mode_v2:true}),'cancelled',0,at,at);r=ledger.get(j.id);}
   else if(r.state!=='cancelled')r=ledger.state(j.id,'cancelled','remote_cancel_acknowledged');
   result={id:cmd.id,result:'cancelled',revision:r.revision};
  }
 }else throw new P.ProtocolError('unknown_queue_command');
 ledger.db.prepare('INSERT INTO remote_control_receipts VALUES(?,?,?)').run(cmd.id,scope.station_id,JSON.stringify(result));ledger.db.exec('COMMIT');return result;
 }catch(e){ledger.db.exec('ROLLBACK');throw e;}}
module.exports={migrate,held,enforceHold,quarantined,apply};
