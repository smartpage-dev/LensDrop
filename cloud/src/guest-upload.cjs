'use strict';
// H5.13.1 guest photo intake is isolated from phones, archive delivery, and public URLs.
const fs=require('node:fs'),fsp=require('node:fs/promises'),crypto=require('node:crypto');
const {Transform}=require('node:stream'),{pipeline}=require('node:stream/promises');
const sharp=require('sharp');
const {requireValue:need,HttpError,id,digest,syncDir}=require('./store.cjs');
const MAX=12*1024*1024, MAX_PIXELS=32_000_000;
const capacity=require('./capacity.cjs');
function migrate(s){s.tx(()=>{
 s.db.exec(`CREATE TABLE IF NOT EXISTS event_guest_links(
  event_id TEXT PRIMARY KEY REFERENCES events(id),token TEXT UNIQUE NOT NULL,
  enabled INTEGER NOT NULL DEFAULT 0 CHECK(enabled IN(0,1)),
  expires INTEGER NOT NULL, max_submissions INTEGER NOT NULL DEFAULT 200,
  revision INTEGER NOT NULL DEFAULT 1, created INTEGER NOT NULL);
 CREATE TABLE IF NOT EXISTS guest_photo_submissions(
  photo_id TEXT PRIMARY KEY REFERENCES photos(id),event_id TEXT NOT NULL REFERENCES events(id),
  link_token TEXT NOT NULL,request_id TEXT NOT NULL,sha256 TEXT NOT NULL,size INTEGER NOT NULL,
  moderation TEXT NOT NULL DEFAULT 'pending' CHECK(moderation IN('pending','approved','rejected')),
  reviewed_at INTEGER,created INTEGER NOT NULL,UNIQUE(link_token,request_id));
 CREATE INDEX IF NOT EXISTS guest_photos_event ON guest_photo_submissions(event_id,moderation,created);`);
 });}
function describe(s,eventId){require('./event-management.cjs').event(s,eventId);const l=s.one('SELECT * FROM event_guest_links WHERE event_id=?',eventId);
 return {event_id:eventId,enabled:!!l?.enabled,expires:l?.expires||null,revision:l?.revision||0,
 max_submissions:l?.max_submissions||200,guest_upload_path:l?'/u/'+l.token:null,
 link_submissions:l?s.one('SELECT count(*) n FROM guest_photo_submissions WHERE link_token=?',l.token).n:0,
 submissions:s.one('SELECT count(*) n FROM guest_photo_submissions WHERE event_id=?',eventId).n};}
function configure(s,eventId,b){need(b&&Object.keys(b).every(k=>['enabled','rotate','hours','revision','max_submissions'].includes(k))&&typeof b.enabled==='boolean'&&Number.isSafeInteger(b.revision),400,'invalid_guest_upload_config');
 need(b.rotate===undefined||typeof b.rotate==='boolean',400,'invalid_rotate');need(b.hours===undefined||Number.isInteger(b.hours)&&b.hours>=1&&b.hours<=168,400,'invalid_expiry');
 need(b.max_submissions===undefined||Number.isInteger(b.max_submissions)&&b.max_submissions>=1&&b.max_submissions<=1000,400,'invalid_limit');
 require('./event-management.cjs').active(s,eventId);const old=s.one('SELECT * FROM event_guest_links WHERE event_id=?',eventId);
 need(b.revision===(old?.revision||0),409,'guest_link_changed_reload');
 if(!old){const token=crypto.randomBytes(16).toString('hex'),t=Date.now();s.run('INSERT INTO event_guest_links(event_id,token,enabled,expires,max_submissions,created) VALUES(?,?,?,?,?,?)',eventId,token,Number(b.enabled),t+(b.hours||24)*3600000,b.max_submissions||200,t);}
 else s.run('UPDATE event_guest_links SET token=?,enabled=?,expires=?,max_submissions=?,revision=revision+1 WHERE event_id=?',b.rotate?crypto.randomBytes(16).toString('hex'):old.token,Number(b.enabled),Date.now()+(b.hours||24)*3600000,b.max_submissions||old.max_submissions,eventId);
 return describe(s,eventId);}
function link(s,token){const l=s.one('SELECT l.*,e.name,e.lifecycle FROM event_guest_links l JOIN events e ON e.id=l.event_id WHERE l.token=?',token);
 need(l&&l.enabled&&l.expires>Date.now()&&l.lifecycle==='active',404,'guest_upload_unavailable');return l;}
function publicConfig(s,token){const l=link(s,token);return {event_name:l.name,enabled:true,max_bytes:MAX,expires:l.expires,
 note:'JPEG only. Every photo is privately reviewed; upload does not automatically publish to Event Album, Slideshow or personal/group delivery.'};}
async function fsync(p){const f=await fsp.open(p,'r+');try{await f.sync();}finally{await f.close();}}
async function rename(from,to){await fsync(from);await fsp.rename(from,to);syncDir(require('node:path').dirname(to));}
async function submit({s,token,req,checkSpace,renderer,maxEventBytes,reservationTTL}){
 const l=link(s,token),requestId=req.headers['x-request-id'],sha=req.headers['x-upload-sha256'];
 need(typeof requestId==='string'&&/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(requestId),400,'guest_request_id_required');
 need(typeof sha==='string'&&/^[0-9a-f]{64}$/.test(sha),400,'guest_checksum_required');
 need((req.headers['content-type']||'').split(';')[0]==='image/jpeg',415,'guest_jpeg_only');
 need(!req.headers['content-encoding'],415,'compressed_body_rejected');
 const len=req.headers['content-length']?Number(req.headers['content-length']):null;
 need(len===null||(Number.isSafeInteger(len)&&len>0&&len<=MAX),413,'guest_photo_size_limit');
 return (async()=>{
  const existing=s.one('SELECT * FROM guest_photo_submissions WHERE link_token=? AND request_id=?',token,requestId);
  if(existing){need(existing.sha256===sha&&(!len||len===existing.size),409,'guest_retry_mismatch');req.resume();return {photo_id:existing.photo_id,state:existing.moderation,duplicate:true,visibility:'private_review'};}
  const used=s.one('SELECT count(*) n FROM guest_photo_submissions WHERE link_token=?',token).n;
  need(used<l.max_submissions,429,'guest_upload_limit_reached');
  capacity.reserve(s,l.event_id,null,len||MAX,maxEventBytes,Infinity,Date.now(),reservationTTL);checkSpace(MAX*3);
  const photoId=id(),temp=s.file('temp',photoId+'.guest'),dTemp=s.file('temp',photoId+'.delivery'),tTemp=s.file('temp',photoId+'.thumb');let size=0;
  const hasher=crypto.createHash('sha256');
  try{
   const limit=new Transform({transform(chunk,_enc,cb){size+=chunk.length;if(size>MAX)return cb(new HttpError(413,'guest_photo_size_limit'));hasher.update(chunk);cb(null,chunk);}});
   await pipeline(req,limit,fs.createWriteStream(temp,{flags:'wx',mode:0o600}));
   need(size>=128&&(!len||size===len),400,'truncated_guest_photo');need(hasher.digest('hex')===sha,422,'guest_checksum_mismatch');
   let meta;await renderer.run(async()=>{try{meta=await sharp(temp,{limitInputPixels:MAX_PIXELS,failOn:'warning'}).metadata();need(meta.format==='jpeg'&&meta.width>=400&&meta.height>=400&&(!meta.pages||meta.pages===1),415,'guest_valid_jpeg_required');
    await sharp(temp,{limitInputPixels:MAX_PIXELS,failOn:'warning'}).rotate().resize({width:2560,height:2560,fit:'inside',withoutEnlargement:true}).jpeg({quality:88}).toFile(dTemp);
    await sharp(temp,{limitInputPixels:MAX_PIXELS,failOn:'warning'}).rotate().resize({width:480,height:480,fit:'inside',withoutEnlargement:true}).jpeg({quality:78}).toFile(tTemp);
   }catch(e){if(e.status)throw e;throw new HttpError(422,'invalid_guest_jpeg');}});
   const prior=s.one('SELECT p.id FROM photos p JOIN guest_photo_submissions g ON g.photo_id=p.id WHERE p.event_id=? AND p.sha256=?',l.event_id,sha);
   if(prior){link(s,token);const same=s.one('SELECT * FROM guest_photo_submissions WHERE link_token=? AND request_id=?',token,requestId);if(same){need(same.sha256===sha&&same.size===size,409,'guest_retry_mismatch');return {photo_id:same.photo_id,state:same.moderation,duplicate:true,visibility:'private_review'};}need(false,409,'guest_photo_already_uploaded');}
   await rename(temp,s.file('originals',photoId+'.jpg'));await rename(dTemp,s.file('delivery',photoId+'.jpg'));await rename(tTemp,s.file('thumbs',photoId+'.jpg'));
   const serviceId=crypto.createHash('sha256').update('lensdrop-guest-service:'+l.event_id).digest('hex').slice(0,32);
   const serviceUuid=serviceId.slice(0,8)+'-'+serviceId.slice(8,12)+'-4'+serviceId.slice(13,16)+'-a'+serviceId.slice(17,20)+'-'+serviceId.slice(20,32);
   const committed=s.tx(()=>{
    const current=link(s,token);need(current.event_id===l.event_id,409,'guest_link_changed_reload');
    const duplicate=s.one('SELECT * FROM guest_photo_submissions WHERE link_token=? AND request_id=?',token,requestId);if(duplicate){need(duplicate.sha256===sha&&duplicate.size===size,409,'guest_retry_mismatch');return {photo_id:duplicate.photo_id,state:duplicate.moderation,duplicate:true,visibility:'private_review'};}
    need(s.one('SELECT count(*) n FROM guest_photo_submissions WHERE link_token=?',token).n<current.max_submissions,429,'guest_upload_limit_reached');
    capacity.reserve(s,l.event_id,null,size,maxEventBytes,Infinity,Date.now(),reservationTTL);
    need(!s.one('SELECT p.id FROM photos p JOIN guest_photo_submissions g ON g.photo_id=p.id WHERE p.event_id=? AND p.sha256=?',l.event_id,sha),409,'guest_photo_already_uploaded');
    s.run('INSERT OR IGNORE INTO devices(id,event_id,label,token_hash,is_service,revoked) VALUES(?,?,?,?,1,1)',serviceUuid,l.event_id,'Guest Upload Intake',digest('guest-service:'+l.event_id));
    s.run('INSERT INTO photos(id,event_id,device_id,filename,size,sha256,status,width,height,created,is_test,projector_visible) VALUES(?,?,?,?,?,?,?,?,?,?,0,0)',
     photoId,l.event_id,serviceUuid,'GUEST-'+photoId+'.jpg',size,sha,'review',meta.width,meta.height,Date.now());
    s.run('INSERT INTO guest_photo_submissions(photo_id,event_id,link_token,request_id,sha256,size,created) VALUES(?,?,?,?,?,?,?)',photoId,l.event_id,token,requestId,sha,size,Date.now());
    return null;
   });
   if(committed)return committed;
   return {photo_id:photoId,state:'pending',duplicate:false,visibility:'private_review',message:'Submitted for staff moderation; not published.'};
  }finally{for(const file of [temp,dTemp,tTemp,...(!s.one('SELECT id FROM photos WHERE id=?',photoId)?['originals','delivery','thumbs'].map(d=>s.file(d,photoId+'.jpg')):[])])await fsp.rm(file,{force:true}).catch(()=>{});}
 })();
}
function submissions(s,eventId){require('./event-management.cjs').event(s,eventId);
 return {event_id:eventId,photos:s.all(`SELECT g.photo_id,g.moderation,g.size,g.created,p.status,p.projector_visible,p.width,p.height
  FROM guest_photo_submissions g JOIN photos p ON p.id=g.photo_id WHERE g.event_id=? ORDER BY g.created DESC LIMIT 200`,eventId)};}
function moderate(s,eventId,photoId,b){need(b&&Object.keys(b).length===1&&['approve_album','approve_slideshow','approve_both','reject'].includes(b.decision),400,'invalid_guest_moderation');
 if(b.decision!=='reject')require('./event-management.cjs').active(s,eventId);
 const g=s.one('SELECT * FROM guest_photo_submissions WHERE event_id=? AND photo_id=?',eventId,photoId);need(g,404,'guest_photo_not_found');
 s.tx(()=>{
  if(b.decision==='reject'){
   s.run("UPDATE photos SET status='hidden',projector_visible=0 WHERE id=?",photoId);
   s.run('UPDATE delivery_items SET released=0 WHERE photo_id=?',photoId);
   s.run('UPDATE collection_memberships SET released=0 WHERE photo_id=?',photoId);
  }else s.run('UPDATE photos SET status=?,projector_visible=? WHERE id=?',b.decision==='approve_slideshow'?'review':'live',Number(b.decision!=='approve_album'),photoId);
  s.run('UPDATE guest_photo_submissions SET moderation=?,reviewed_at=? WHERE photo_id=?',b.decision==='reject'?'rejected':'approved',Date.now(),photoId);
 });
 return {photo_id:photoId,decision:b.decision,album_photo_status:b.decision==='reject'?'hidden':b.decision==='approve_slideshow'?'review':'live',projector_approved:['approve_slideshow','approve_both'].includes(b.decision)};}
module.exports={MAX,migrate,describe,configure,link,publicConfig,submit,submissions,moderate};
