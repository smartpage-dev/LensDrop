'use strict';
// Optional integration test against the exact retained RC2 server, never a production endpoint.
const {test}=require('node:test'),assert=require('node:assert/strict'),crypto=require('node:crypto');
const {fixture,P}=require('../../../cloud/tests/h5-fixture.cjs');
test('Beta 2 Photographer-token private camera ingress, retry, scope and dedup',async()=>{
 const f=await fixture();try{
 const d=await f.enroll(),other=await f.enroll();
 require('../../../cloud/src/photo-controls.cjs').savePolicy(f.app.store,f.event.id,{gallery_auto:true,projector_auto:true,revision:0});
 const identity=await f.call('/v1/device',undefined,d.token);assert.equal(identity.status,200);assert.equal(identity.body.device_id,d.id);assert.equal(identity.body.event.id,f.event.id);assert.equal(identity.body.capabilities.camera_inbox_v1,true);
 const b=await f.jpeg('#413765'),sha=P.hash(b),id=crypto.randomUUID(),body={client_id:id,filename:'USB-'+id+'.jpg',size:b.length,sha256:sha,archive_private:true,ingest_source:'camera_gateway'};
 const start=await f.call('/v1/uploads',body,d.token);assert.equal(start.status,201,JSON.stringify(start));assert.equal(start.body.archive_private,true);assert.equal(start.body.delivery_id,null);
 const again=await f.call('/v1/uploads',body,d.token);assert.equal(again.status,200);assert.equal(again.body.upload_id,start.body.upload_id);
 const route='/v1/uploads/'+start.body.upload_id;assert.equal((await f.call(route,undefined,other.token)).status,404);
 const chunk=await fetch(f.base+route+'/chunks?offset=0',{method:'POST',headers:{Authorization:'Bearer '+d.token,'Content-Type':'application/octet-stream','X-Chunk-SHA256':sha},body:b});assert.equal(chunk.status,200);await chunk.arrayBuffer();
 const done=await f.call(route+'/complete',{},d.token);assert.equal(done.status,200);assert.equal(done.body.receipt.sha256,sha);assert.equal(done.body.receipt.bytes,b.length);
 const photo=done.body.receipt.photo_id,p=f.app.store.one('SELECT status,projector_visible FROM photos WHERE id=?',photo);assert.equal(p.status,'review');assert.equal(p.projector_visible,0);
 const retry=await f.call('/v1/uploads',body,d.token);assert.equal(retry.status,200);assert.equal(retry.body.receipt.photo_id,photo);assert.equal(retry.body.state,'complete');
 const inbox=await f.call('/v1/device/camera-inbox',undefined,d.token);assert.equal(inbox.body.photos[0].photo_id,photo);assert.equal((await f.call('/v1/device/camera-inbox',undefined,other.token)).body.photos.length,0);
 const duplicate=crypto.randomUUID(),second=await f.call('/v1/uploads',{...body,client_id:duplicate,filename:'USB-'+duplicate+'.jpg'},d.token);assert.equal(second.status,201);assert.notEqual(second.body.upload_id,start.body.upload_id);
 const route2='/v1/uploads/'+second.body.upload_id;const chunk2=await fetch(f.base+route2+'/chunks?offset=0',{method:'POST',headers:{Authorization:'Bearer '+d.token,'Content-Type':'application/octet-stream','X-Chunk-SHA256':sha},body:b});assert.equal(chunk2.status,200);await chunk2.arrayBuffer();const done2=await f.call(route2+'/complete',{},d.token);assert.equal(done2.status,200);assert.equal(done2.body.receipt.photo_id,photo);
 }finally{await f.close();}
});
