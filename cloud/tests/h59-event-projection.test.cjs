'use strict';
const {test}=require('node:test'),assert=require('node:assert/strict'),fs=require('node:fs'),os=require('node:os'),path=require('node:path');
const sharp=require('sharp');const {createApp}=require('../src/server.cjs');const {digest,id}=require('../src/store.cjs');
const key='lensdrop-h59-test-admin-key-0000000000000000';
async function fixture(){const dir=fs.mkdtempSync(path.join(os.tmpdir(),'lensdrop-h59-'));let app=createApp({dataDir:dir,adminKey:key,freeReserve:0});await new Promise(r=>app.server.listen(0,'127.0.0.1',r));const base=`http://127.0.0.1:${app.server.address().port}`;
 const call=async(route,body,auth=key)=>{const r=await fetch(base+route,{method:body===undefined?'GET':'POST',headers:{Authorization:'Bearer '+auth,...(body===undefined?{}:{'Content-Type':'application/json'})},body:body===undefined?undefined:JSON.stringify(body)});const text=await r.text();let value;try{value=JSON.parse(text);}catch{value=text;}return{status:r.status,body:value};};
 const event=async(name='Event A')=>(await call('/v1/events',{name,policy:'live'})).body;
 const dev=async(e)=>(await call(`/v1/events/${e.id}/devices`,{label:'Phone A'})).body;
 const upload=async(e,d,color)=>{const b=await sharp({create:{width:100,height:100,channels:3,background:color}}).jpeg().toBuffer();const u=(await call('/v1/uploads',{client_id:id(),filename:'TEST.JPG',size:b.length,sha256:digest(b),archive_private:true},d.token)).body;const r=await fetch(base+`/v1/uploads/${u.upload_id}/chunks?offset=0`,{method:'POST',headers:{Authorization:'Bearer '+d.token,'X-Chunk-SHA256':digest(b)},body:b});assert.equal(r.status,200);return(await call(`/v1/uploads/${u.upload_id}/complete`,{},d.token)).body.receipt.photo_id;};
 return{app,dir,call,event,dev,upload,close:async()=>{await app.close();fs.rmSync(dir,{recursive:true,force:true});}};
}
test('projection-only review photo never becomes public gallery; per-event and staff scoped',async()=>{const f=await fixture();try{const e=await f.event(),d=await f.dev(e),other=await f.event('Event B'),d2=await f.dev(other),photo=await f.upload(e,d,'#336699');
<<<<<<< Updated upstream
 assert.equal(f.app.store.one('PRAGMA user_version').user_version,11);
=======
 assert.equal(f.app.store.one('PRAGMA user_version').user_version,17);
>>>>>>> Stashed changes
 assert.equal((await f.call('/v1/device/slideshow',undefined,d2.token)).body.event_id,other.id);
 const p=(await f.call(`/v1/events/${e.id}/presentation`,{enabled:true})).body;
 assert.equal((await f.call('/v1'+p.slideshow_path,undefined,'')).body.total,0);
 assert.equal((await f.call('/v1/photos/'+photo+'/projector',{visible:true},d.token)).status,401);
 assert.equal((await f.call('/v1/photos/'+photo+'/projector',{visible:true})).status,200);
 assert.equal((await f.call('/v1'+p.slideshow_path,undefined,'')).body.total,1);
 assert.equal((await f.call('/v1/g/'+e.slug,undefined,'')).body.total,0);
 assert.equal((await f.call('/v1/device/slideshow',undefined,d.token)).body.slideshow_path,p.slideshow_path);
 await f.call('/v1/photos/'+photo+'/projector',{visible:false});assert.equal((await f.call('/v1'+p.slideshow_path,undefined,'')).body.total,0);
 await f.call('/v1/photos/'+photo+'/projector',{visible:true});await f.call('/v1/photos/'+photo+'/status',{status:'hidden'});
 assert.equal((await f.call('/v1'+p.slideshow_path,undefined,'')).body.total,0);
 assert.equal((await f.call('/v1/photos/'+photo+'/projector',{visible:true})).status,409);
}finally{await f.close();}});
test('event lifecycle requires name confirmation, blocks new uploads/invites, retains existing public links',async()=>{const f=await fixture();try{const e=await f.event(),d=await f.dev(e),photo=await f.upload(e,d,'#112233');
 assert.equal((await f.call(`/v1/events/${e.id}/lifecycle`,{lifecycle:'closed',confirm_name:'wrong'})).status,409);
 assert.equal((await f.call(`/v1/events/${e.id}/lifecycle`,{lifecycle:'closed',confirm_name:e.id})).status,409);
 assert.equal((await f.call(`/v1/events/${e.id}/lifecycle`,{lifecycle:'closed',confirm_name:'Event A'})).status,200);
 assert.equal((await f.call(`/v1/events/${e.id}/devices`,{label:'Later phone'})).status,409);
 assert.equal((await f.call(`/v1/events/${e.id}/pairings`,{kind:'phone',label:'Later',origin:'https://example.com'})).status,409);
 assert.equal((await f.call('/v1/uploads',{client_id:id(),filename:'A.JPG',size:10,sha256:'a'.repeat(64)},d.token)).status,409);
 assert.equal((await f.call('/v1/g/'+e.slug,undefined,'')).status,200);
 assert.equal((await f.call(`/v1/events/${e.id}/lifecycle`,{lifecycle:'archived',confirm_name:'Event A'})).status,200);
 assert.equal((await f.call(`/v1/events/${e.id}/lifecycle`,{lifecycle:'active',confirm_name:'Event A'})).status,409);
 assert.equal((await f.call(`/v1/events/${e.id}/lifecycle`,{lifecycle:'closed',confirm_name:'Event A'})).status,200);
 assert.equal((await f.call(`/v1/events/${e.id}/lifecycle`,{lifecycle:'active',confirm_name:'Event A'})).status,200);
 assert.equal(f.app.store.one('SELECT id FROM photos WHERE id=?',photo).id,photo);
}finally{await f.close();}});
test('slideshow token rotation invalidates printed link, phone sees new token only',async()=>{const f=await fixture();try{const e=await f.event(),d=await f.dev(e);const old=(await f.call(`/v1/events/${e.id}/presentation`,{enabled:true})).body;
 const first=(await f.call('/v1/device/slideshow',undefined,d.token)).body;
 assert.equal(first.slideshow_path,old.slideshow_path);
 const next=(await f.call(`/v1/events/${e.id}/presentation/rotate`,{})).body;
 assert.equal((await f.call('/v1'+old.slideshow_path,undefined,'')).status,404);
 assert.equal((await f.call('/v1/device/slideshow',undefined,d.token)).body.slideshow_path,next.slideshow_path);
 await f.call(`/v1/events/${e.id}/presentation`,{enabled:false});
 assert.equal((await f.call('/v1/device/slideshow',undefined,d.token)).body.slideshow_path,null);
}finally{await f.close();}});
test('explicit auto-projector policy publishes only projector, not guest gallery or test photos',async()=>{const f=await fixture();try{const e=await f.event(),d=await f.dev(e);
 const p=(await f.call(`/v1/events/${e.id}/presentation`,{enabled:true,settings:{auto_projector_new:true}})).body;
 const photo=await f.upload(e,d,'#998877');
 assert.equal((await f.call('/v1'+p.slideshow_path,undefined,'')).body.total,1);
 assert.equal((await f.call('/v1/g/'+e.slug,undefined,'')).body.total,0);
 assert.equal(f.app.store.one('SELECT status,projector_visible FROM photos WHERE id=?',photo).status,'review');
 assert.equal(f.app.store.one('SELECT status,projector_visible FROM photos WHERE id=?',photo).projector_visible,1);
 await f.call(`/v1/events/${e.id}/presentation`,{settings:{auto_projector_new:false}});
 const second=await f.upload(e,d,'#334411');assert.equal(f.app.store.one('SELECT projector_visible FROM photos WHERE id=?',second).projector_visible,0);
}finally{await f.close();}});
test('delete only empty archived event, with exact ID/name; nonempty event preserved',async()=>{const f=await fixture();try{
 const empty=await f.event('Empty event');
 await f.call(`/v1/events/${empty.id}/lifecycle`,{lifecycle:'closed',confirm_name:'Empty event'});
 await f.call(`/v1/events/${empty.id}/lifecycle`,{lifecycle:'archived',confirm_name:'Empty event'});
 assert.equal((await f.call(`/v1/events/${empty.id}/delete-empty`,{confirm_id:empty.id,confirm_name:'wrong'})).status,409);
 assert.equal((await f.call(`/v1/events/${empty.id}/delete-empty`,{confirm_id:empty.id,confirm_name:'Empty event'})).status,200);
 assert.equal((await f.call(`/v1/events/${empty.id}/lifecycle`)).status,404);
 const e=await f.event('Not empty'),d=await f.dev(e),photo=await f.upload(e,d,'#123321');
 await f.call(`/v1/events/${e.id}/lifecycle`,{lifecycle:'closed',confirm_name:'Not empty'});
 await f.call(`/v1/events/${e.id}/lifecycle`,{lifecycle:'archived',confirm_name:'Not empty'});
 assert.equal((await f.call(`/v1/events/${e.id}/delete-empty`,{confirm_id:e.id,confirm_name:'Not empty'})).status,409);
 assert.equal(f.app.store.one('SELECT id FROM photos WHERE id=?',photo).id,photo);
}finally{await f.close();}});
test('migration from schema7 preserves existing live slideshow audience and event identity',async()=>{
 const dir=fs.mkdtempSync(path.join(os.tmpdir(),'lensdrop-h59-migration-'));let app;
 try{
  app=createApp({dataDir:dir,adminKey:key,freeReserve:0});
  const eid=id(),did=id(),pid=id();app.store.run('INSERT INTO events(id,name,slug,policy,created) VALUES(?,?,?,?,?)',eid,'Existing wedding','a'.repeat(32),'review',1);
  app.store.run('INSERT INTO devices(id,event_id,label,token_hash) VALUES(?,?,?,?)',did,eid,'Existing phone',digest('old-token'));
  app.store.run('INSERT INTO photos(id,event_id,device_id,filename,size,sha256,status,width,height,created,is_test,projector_visible) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)',pid,eid,did,'original.jpg',1,digest('old'),'live',1,1,2,0,1);
  app.store.close();app=null;
  const {DatabaseSync}=require('node:sqlite');const db=new DatabaseSync(path.join(dir,'lensdrop.sqlite'));
  db.exec('ALTER TABLE events DROP COLUMN lifecycle;ALTER TABLE photos DROP COLUMN projector_visible;PRAGMA user_version=7;');db.close();
  app=createApp({dataDir:dir,adminKey:key,freeReserve:0});
<<<<<<< Updated upstream
  assert.equal(app.store.one('PRAGMA user_version').user_version,11);
=======
  assert.equal(app.store.one('PRAGMA user_version').user_version,17);
>>>>>>> Stashed changes
  assert.equal(app.store.one('SELECT projector_visible FROM photos WHERE id=?',pid).projector_visible,1);
  assert.equal(app.store.one('SELECT lifecycle FROM events WHERE id=?',eid).lifecycle,'active');
  assert.equal(app.store.one('SELECT id FROM events WHERE id=?',eid).id,eid);
 }finally{if(app)app.store.close();fs.rmSync(dir,{recursive:true,force:true});}
});
