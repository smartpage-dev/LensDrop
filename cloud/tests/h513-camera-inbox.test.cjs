'use strict';
const test=require('node:test'),assert=require('node:assert/strict'),crypto=require('node:crypto');
const {fixture,P}=require('./h5-fixture.cjs');
test('H5.13 delegated camera token uploads verified JPEG privately to its existing photographer inbox',async()=>{
 const f=await fixture();try{
 const d=await f.enroll(),other=await f.enroll(),created=await f.call('/v1/devices/'+d.id+'/camera-gateway-tokens',{label:'Canon S5IIX gateway'});
 assert.equal(created.status,201,JSON.stringify(created));assert.equal(created.body.device_id,d.id);
 assert.equal((await f.call('/v1/device/camera-inbox',undefined,created.body.token)).status,403);
 assert.equal((await f.call('/v1/device/collections?kind=group',undefined,created.body.token)).status,403);
 const bytes=await f.jpeg('#113355'),spec={client_id:crypto.randomUUID(),filename:'CAM001.JPG',size:bytes.length,sha256:P.hash(bytes),ingest_source:'camera_gateway',archive_private:true};
 assert.equal((await f.call('/v1/uploads',{...spec,archive_private:false},created.body.token)).status,400);
 const started=await f.call('/v1/uploads',spec,created.body.token);assert.equal(started.status,201,JSON.stringify(started));
 const start2=await f.call('/v1/uploads',spec,created.body.token);assert.equal(start2.status,200);assert.equal(start2.body.upload_id,started.body.upload_id);
 let chunk=await fetch(f.base+'/v1/uploads/'+started.body.upload_id+'/chunks?offset=0',{method:'POST',headers:{Authorization:'Bearer '+created.body.token,'Content-Type':'application/octet-stream','X-Chunk-SHA256':P.hash(bytes)},body:bytes});assert.equal(chunk.status,200);await chunk.arrayBuffer();
 const done=await f.call('/v1/uploads/'+started.body.upload_id+'/complete',{},created.body.token);assert.equal(done.status,200,JSON.stringify(done));const photo=done.body.receipt.photo_id;
 assert.equal((await f.call('/v1/device/camera-inbox',undefined,d.token)).body.photos[0].photo_id,photo);
 assert.equal((await f.call('/v1/device/camera-inbox',undefined,other.token)).body.photos.length,0);
 assert.equal((await f.call('/v1/events/'+f.event.id+'/camera-inbox')).body.photos.length,1);
 assert.equal((await f.call('/v1/g/'+f.event.slug,undefined,'')).body.total,0);
 assert.equal(f.app.store.one('SELECT count(*) n FROM camera_inbox WHERE photo_id=?',photo).n,1);
 await f.restart();assert.equal((await f.call('/v1/device/camera-inbox',undefined,d.token)).body.photos[0].photo_id,photo);
 assert.equal((await f.call('/v1/device/camera-inbox/'+photo+'/ack',{},d.token)).status,200);
 const tokenId=created.body.token_id;assert.equal((await f.call('/v1/camera-gateway-tokens/'+tokenId+'/revoke',{})).status,200);
 assert.equal((await f.call('/v1/uploads',{...spec,client_id:crypto.randomUUID()},created.body.token)).status,401);
 assert.equal((await f.call('/v1/device/camera-inbox',undefined,d.token)).status,200);
 }finally{await f.close();}
});
