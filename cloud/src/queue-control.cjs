'use strict';
// Owner requests are intent, not proof of execution. Only the assigned station may acknowledge.
const {requireValue:need,id}=require('./store.cjs');
const P=require('../shared/print-protocol.cjs');
const CANCELLABLE=['awaiting_file','receiving','ready','failed_before_submit','authorization_expired'];
function migrate(s){s.db.exec(`
 CREATE TABLE IF NOT EXISTS station_control_capabilities(station_id TEXT PRIMARY KEY,seen INTEGER NOT NULL,hold INTEGER NOT NULL DEFAULT 0);
 CREATE TABLE IF NOT EXISTS station_commands(id TEXT PRIMARY KEY,event_id TEXT NOT NULL,station_id TEXT NOT NULL,kind TEXT NOT NULL,job_id TEXT,state TEXT NOT NULL DEFAULT 'pending',result TEXT,created INTEGER NOT NULL,ack_at INTEGER);
 CREATE INDEX IF NOT EXISTS station_commands_pending ON station_commands(station_id,state,created);
 CREATE UNIQUE INDEX IF NOT EXISTS station_command_one_pending ON station_commands(station_id) WHERE state='pending';
 `);}
function status(s,event){return {stations:s.all('SELECT c.* FROM station_control_capabilities c JOIN print_stations st ON st.id=c.station_id WHERE st.event_id=?',event),commands:s.all("SELECT * FROM station_commands WHERE event_id=? ORDER BY (state='pending') DESC,created DESC,id LIMIT 200",event)};}
function pending(s,job){return !!s.one("SELECT id FROM station_commands WHERE job_id=? AND (state='pending' OR (state='rejected' AND result IN ('local_history_missing','identity_conflict'))) AND kind='cancel'",job);}
function request(s,event,b){need(b&&['cancel','pause','release_hold'].includes(b.kind)&&P.UUID.test(b.station_id||'')&&Object.keys(b).every(k=>['kind','station_id','job_id'].includes(k)),400,'invalid_queue_command');
 const st=s.one('SELECT * FROM print_stations WHERE id=? AND event_id=? AND revoked=0',b.station_id,event);need(st,404,'station_not_found');
 const cap=s.one('SELECT * FROM station_control_capabilities WHERE station_id=?',st.id);need(cap,409,'station_control_upgrade_required');
 if(b.kind==='cancel'){need(P.UUID.test(b.job_id||''),400,'invalid_job_id');const j=s.one('SELECT * FROM print_jobs WHERE id=? AND event_id=? AND station_id=?',b.job_id,event,st.id);need(j,404,'print_job_not_found');need(CANCELLABLE.includes(j.state)&&!j.submission_irreversible,409,'cannot_cancel_submitted_print');}else need(b.job_id===undefined,400,'invalid_queue_command');
 return s.tx(()=>{const old=s.one("SELECT * FROM station_commands WHERE station_id=? AND state='pending'",st.id);if(old){need(old.kind===b.kind&&old.job_id===(b.job_id||null),409,'station_command_pending');return old;}
  if(b.kind==='release_hold')need(cap.hold,409,'no_remote_hold');
  const key=id();s.run('INSERT INTO station_commands(id,event_id,station_id,kind,job_id,created) VALUES(?,?,?,?,?,?)',key,event,st.id,b.kind,b.job_id||null,Date.now());return s.one('SELECT * FROM station_commands WHERE id=?',key);});}
function poll(s,st){s.run('INSERT INTO station_control_capabilities(station_id,seen) VALUES(?,?) ON CONFLICT(station_id) DO UPDATE SET seen=excluded.seen',st.id,Date.now());const cmd=s.one("SELECT * FROM station_commands WHERE station_id=? AND state='pending' ORDER BY created LIMIT 1",st.id);const hold=!!s.one('SELECT hold FROM station_control_capabilities WHERE station_id=?',st.id).hold;if(!cmd)return {protocol:1,hold,command:null};const j=cmd.job_id?s.one('SELECT * FROM print_jobs WHERE id=? AND station_id=?',cmd.job_id,st.id):null;return {protocol:1,hold,command:{...cmd,job:j?JSON.parse(j.spec):null,report_revision:j?.report_revision||0,cloud_state:j?.state||null}};}
function acknowledge(s,st,b){need(b&&P.UUID.test(b.id||'')&&['cancelled','too_late','local_history_missing','identity_conflict','paused','hold_released'].includes(b.result)&&Object.keys(b).every(k=>['id','result','revision'].includes(k)),400,'invalid_queue_ack');
 return s.tx(()=>{const cmd=s.one('SELECT * FROM station_commands WHERE id=? AND station_id=? AND event_id=?',b.id,st.id,st.event_id);need(cmd,404,'queue_command_not_found');if(cmd.state!=='pending'){need(cmd.result===b.result,409,'queue_ack_conflict');return cmd;}
  if(cmd.kind==='cancel'){
   need(['cancelled','too_late','local_history_missing','identity_conflict'].includes(b.result),400,'invalid_queue_ack');
   if(['local_history_missing','identity_conflict'].includes(b.result)){s.run('UPDATE station_control_capabilities SET hold=1 WHERE station_id=?',st.id);s.run("UPDATE print_stations SET paused=1,queue_mode='paused' WHERE id=?",st.id);}
   if(b.result==='cancelled'){const j=s.one('SELECT * FROM print_jobs WHERE id=? AND station_id=?',cmd.job_id,st.id);need(j&&!j.submission_irreversible&&(CANCELLABLE.includes(j.state)||j.state==='cancelled'),409,'cloud_submission_conflict');need(Number.isSafeInteger(b.revision)&&b.revision>0&&(j.state==='cancelled'?b.revision>=j.report_revision:b.revision>j.report_revision),409,'stale_queue_ack');s.run("UPDATE print_jobs SET state='cancelled',report_revision=?,updated=?,terminal_at=CASE WHEN terminal_at=0 THEN ? ELSE terminal_at END WHERE id=?",b.revision,Date.now(),Date.now(),j.id);}
  }else {need(b.result===(cmd.kind==='pause'?'paused':'hold_released')&&b.revision===undefined,400,'invalid_queue_ack');s.run('UPDATE station_control_capabilities SET hold=? WHERE station_id=?',Number(cmd.kind==='pause'),st.id);s.run("UPDATE print_stations SET paused=1,queue_mode='paused' WHERE id=?",st.id);}
  s.run('UPDATE station_commands SET state=?,result=?,ack_at=? WHERE id=?',['cancelled','paused','hold_released'].includes(b.result)?'acknowledged':'rejected',b.result,Date.now(),cmd.id);return s.one('SELECT * FROM station_commands WHERE id=?',cmd.id);});}
async function route(c){const {p,method,req,res,store:s,admin,readJSON,json,locked}=c;let m=/^\/v1\/events\/([0-9a-f-]+)\/queue-control$/.exec(p);if(m&&['GET','POST'].includes(method)){admin(req);need(s.one('SELECT id FROM events WHERE id=?',m[1]),404,'event_not_found');if(method==='GET')json(res,200,status(s,m[1]));else json(res,201,request(s,m[1],await readJSON(req)));return true;}
 if(method!=='POST'||!['/v1/station/controls/poll','/v1/station/controls/ack'].includes(p))return false;
 const b=await readJSON(req);need(b&&typeof b==='object'&&!Array.isArray(b),400,'invalid_queue_command');const st=require('./onboarding-print.cjs').station(s,req);
 if(p.endsWith('/poll')){need(b.protocol===1&&Object.keys(b).length===1,400,'unsupported_queue_protocol');json(res,200,poll(s,st));}else {const cmd=s.one('SELECT job_id FROM station_commands WHERE id=? AND station_id=?',b.id||'',st.id);if(cmd?.job_id)await locked('print:'+cmd.job_id,async()=>json(res,200,acknowledge(s,require('./onboarding-print.cjs').station(s,req),b)));else json(res,200,acknowledge(s,st,b));}return true;}
module.exports={migrate,status,pending,request,poll,acknowledge,route};
