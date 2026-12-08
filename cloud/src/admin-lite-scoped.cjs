'use strict';
// H5.13.2: Explicit, event-scoped, revocable Admin Lite grants, not the global Admin Key.
// Requests are served through a deliberately narrow namespace. No generic admin() bypass.
const crypto=require('node:crypto');
const {requireValue:need,digest,id}=require('./store.cjs');
const PERMISSIONS=['pairing','guest_review','print_monitor'];
const UUID='[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}';
function migrate(s){s.tx(()=>{s.db.exec(`CREATE TABLE IF NOT EXISTS admin_lite_grants(
 id TEXT PRIMARY KEY,event_id TEXT NOT NULL REFERENCES events(id),label TEXT NOT NULL,
 token_hash TEXT UNIQUE NOT NULL,permissions TEXT NOT NULL,expires INTEGER NOT NULL,
 created INTEGER NOT NULL,revoked INTEGER NOT NULL DEFAULT 0 CHECK(revoked IN(0,1)),last_seen INTEGER);
 CREATE INDEX IF NOT EXISTS admin_lite_event ON admin_lite_grants(event_id,expires);`);
 if(s.one('PRAGMA user_version').user_version<14)s.db.exec('PRAGMA user_version=14');});}
function publicGrant(r){return {id:r.id,event_id:r.event_id,label:r.label,permissions:JSON.parse(r.permissions),created:r.created,expires:r.expires,revoked:!!r.revoked,last_seen:r.last_seen};}
function create(s,eventId,b){require('./event-management.cjs').active(s,eventId);
 need(b&&typeof b.label==='string'&&b.label.trim().length>=2&&b.label.length<=80&&!/[\x00-\x1f]/.test(b.label),400,'invalid_staff_label');
 need(Array.isArray(b.permissions)&&b.permissions.length>0&&b.permissions.length<=PERMISSIONS.length&&new Set(b.permissions).size===b.permissions.length&&b.permissions.every(p=>PERMISSIONS.includes(p)),400,'invalid_staff_permissions');
 need(Number.isInteger(b.hours)&&b.hours>=1&&b.hours<=168,400,'invalid_staff_expiry');
 const token=crypto.randomBytes(32).toString('base64url'),issued=Date.now(),key=id();
 s.run('INSERT INTO admin_lite_grants(id,event_id,label,token_hash,permissions,expires,created) VALUES(?,?,?,?,?,?,?)',key,eventId,b.label.trim(),digest(token),JSON.stringify(b.permissions),issued+b.hours*3600000,issued);
 return {...publicGrant(s.one('SELECT * FROM admin_lite_grants WHERE id=?',key)),token,note:'Copy this token once into Admin Lite. This is NOT the Cloud Admin Key.'};}
function grants(s,eventId){require('./event-management.cjs').event(s,eventId);return {grants:s.all('SELECT * FROM admin_lite_grants WHERE event_id=? ORDER BY created DESC LIMIT 100',eventId).map(publicGrant)};}
function revoke(s,grantId){const x=s.one('SELECT * FROM admin_lite_grants WHERE id=?',grantId);need(x,404,'staff_grant_not_found');s.run('UPDATE admin_lite_grants SET revoked=1 WHERE id=?',grantId);return {...publicGrant({...x,revoked:1}),token_revoked:true};}
function bearer(req){return /^Bearer (.+)$/.exec(req.headers.authorization||'')?.[1]||'';}
function access(s,req,permission,eventId){const g=s.one('SELECT * FROM admin_lite_grants WHERE token_hash=? AND revoked=0',digest(bearer(req)));
 need(g&&g.expires>Date.now(),401,'admin_lite_token_invalid_or_expired');
 need(!eventId||g.event_id===eventId,403,'admin_lite_wrong_event');
 if(permission)need(JSON.parse(g.permissions).includes(permission),403,'admin_lite_permission_denied');
 s.run('UPDATE admin_lite_grants SET last_seen=? WHERE id=?',Date.now(),g.id);return g;}
function scopeRoute(oid){return '^/v1/admin-lite/events/('+UUID+')/'+oid+'$';}
async function route(c){const {method,p,url,req,res,store:s,admin,readJSON,json,serveFile,device,locked}=c;
 let m;
 if((m=new RegExp('^/v1/events/('+UUID+')/admin-lite-grants$').exec(p))&&['GET','POST'].includes(method)){
  admin(req);return json(res,method==='GET'?200:201,method==='GET'?grants(s,m[1]):create(s,m[1],await readJSON(req))),true;
 }
 if((m=new RegExp('^/v1/admin-lite-grants/('+UUID+')/revoke$').exec(p))&&method==='POST'){
  admin(req);await readJSON(req);return json(res,200,revoke(s,m[1])),true;
 }
 if(!p.startsWith('/v1/admin-lite/'))return false;
 if(p==='/v1/admin-lite/events'&&method==='GET'){
  const g=access(s,req);const e=s.one('SELECT id,name,lifecycle FROM events WHERE id=?',g.event_id);
  need(e,404,'event_not_found');json(res,200,[{...e,permissions:JSON.parse(g.permissions),grant_label:g.label,grant_expires:g.expires}]);return true;
 }
 if((m=new RegExp(scopeRoute('state')).exec(p))&&method==='GET'){
  const g=access(s,req,'pairing',m[1]);const devices=s.all('SELECT id,label,revoked,admin_archived,last_seen FROM devices WHERE event_id=? AND is_service=0 ORDER BY label',g.event_id);
  return json(res,200,{event_id:g.event_id,devices:devices.map(d=>({...d,revoked:!!d.revoked,admin_archived:!!d.admin_archived,online_recently:!!d.last_seen&&Date.now()-d.last_seen<90000})),
   count:devices.length,scope:'pairing_only_no_media'}),true;
 }
 if((m=new RegExp(scopeRoute('pairings')).exec(p))&&method==='GET'){
  access(s,req,'pairing',m[1]);return json(res,200,s.all('SELECT id,kind,label,state,expires,entity_id,created,approval_failures FROM pairing_invites WHERE event_id=? ORDER BY created DESC LIMIT 100',m[1])),true;
 }
 if((m=new RegExp(scopeRoute('pairings')).exec(p))&&method==='POST'){
  const grant=access(s,req,'pairing',m[1]);
  // Reuse the original pairing state machine. Constrain permissions BEFORE forwarding.
  const originalRead=readJSON,readScoped=async request=>{
   const b=await originalRead(request);need(!b.kind||b.kind==='phone',403,'staff_station_pairing_denied');
   need(b.permissions&&typeof b.permissions==='object'&&!Array.isArray(b.permissions)&&Object.keys(b.permissions).length===0,403,'staff_print_grant_denied');
   need(b.reactivate!==true,403,'staff_reactivation_denied');
   return b;
  };
  return await require('./onboarding-print.cjs').route({...c,p:'/v1/events/'+m[1]+'/pairings',admin:()=>{},readJSON:readScoped,staffPairing:()=>{const current=access(s,req,'pairing',grant.event_id);return current.id;}});
 }
 if((m=new RegExp('^/v1/admin-lite/pairings/('+UUID+')/approve$').exec(p))&&method==='POST'){
  const inv=s.one('SELECT event_id,kind FROM pairing_invites WHERE id=?',m[1]);need(inv&&inv.kind==='phone',404,'phone_invitation_not_found');access(s,req,'pairing',inv.event_id);
  return await require('./onboarding-print.cjs').route({...c,p:'/v1/pairings/'+m[1]+'/approve',admin:()=>{},staffPairing:()=>access(s,req,'pairing',inv.event_id).id});
 }
 if((m=new RegExp('^/v1/admin-lite/devices/('+UUID+')/revoke$').exec(p))&&method==='POST'){
  const d=s.one('SELECT id,event_id FROM devices WHERE id=? AND is_service=0',m[1]);need(d,404,'device_not_found');access(s,req,'pairing',d.event_id);await readJSON(req);
  access(s,req,'pairing',d.event_id);need(!require('./onboarding-print.cjs').devicePermissions(s,d).print,403,'staff_revoke_of_print_device_denied');s.run('UPDATE devices SET revoked=1 WHERE id=?',d.id);return json(res,200,{ok:true,device_id:d.id}),true;
 }
 if((m=new RegExp(scopeRoute('guest-submissions')).exec(p))&&method==='GET'){
  access(s,req,'guest_review',m[1]);return json(res,200,require('./guest-upload.cjs').submissions(s,m[1])),true;
 }
 if((m=new RegExp(scopeRoute('guest-submissions/('+UUID+')/moderate')).exec(p))&&method==='POST'){
  access(s,req,'guest_review',m[1]);return json(res,200,require('./guest-upload.cjs').moderate(s,m[1],m[2],await readJSON(req))),true;
 }
 if((m=new RegExp(scopeRoute('guest-submissions/('+UUID+')/thumb')).exec(p))&&method==='GET'){
  access(s,req,'guest_review',m[1]);need(s.one('SELECT photo_id FROM guest_photo_submissions WHERE event_id=? AND photo_id=?',m[1],m[2]),404,'guest_photo_not_found');
  await serveFile(res,s.file('thumbs',m[2]+'.jpg'),'image/jpeg');return true;
 }
 if((m=new RegExp(scopeRoute('print-monitor')).exec(p))&&method==='GET'){
  access(s,req,'print_monitor',m[1]);const data=require('./print-reliability.cjs').describe(s,m[1]);return json(res,200,data),true;
 }
 need(false,404,'admin_lite_route_not_found');
}
module.exports={migrate,create,grants,revoke,access,route,PERMISSIONS};
