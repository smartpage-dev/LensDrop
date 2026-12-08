'use strict';
const test=require('node:test'),assert=require('node:assert/strict'),crypto=require('node:crypto'),sharp=require('sharp');
const {fixture,P}=require('./h5-fixture.cjs');
async function guestPost(f,url,bytes,requestId=crypto.randomUUID(),sha=P.hash(bytes)){
 const r=await fetch(f.base+url,{method:'POST',headers:{'Content-Type':'image/jpeg','Content-Length':String(bytes.length),'X-Request-Id':requestId,'X-Upload-SHA256':sha},body:bytes});return {status:r.status,body:await r.json(),requestId};
}
test('H5.13.1 guest QR upload is privately moderated with independent album/slideshow switches, idempotent retry, and durable restart',async()=>{
 const f=await fixture();try{
 const event=f.event;
 const noGuest=await f.call('/v1/events/'+event.id+'/guest-upload');assert.equal(noGuest.status,200);assert.equal(noGuest.body.enabled,false);
 const disabled=await f.call('/v1/events/'+event.id+'/guest-upload',{enabled:true,revision:0,hours:24,max_submissions:3});
 assert.equal(disabled.status,200,JSON.stringify(disabled));assert.equal(disabled.body.enabled,true);
 const link=disabled.body.guest_upload_path;assert.match(link,/^\/u\/[0-9a-f]{32}$/);
 const viewer=await fetch(f.base+link);assert.equal(viewer.status,200);
 assert.equal((await f.call('/v1'+link,undefined,'')).status,200);
 const jpg=await sharp({create:{width:640,height:480,channels:3,background:'#a9b5c6'}}).jpeg().toBuffer();
 const uploaded=await guestPost(f,'/v1'+link+'/photos',jpg);assert.equal(uploaded.status,201,JSON.stringify(uploaded));
 assert.equal(uploaded.body.state,'pending');assert.equal(uploaded.body.visibility,'private_review');
 const duplicated=await guestPost(f,'/v1'+link+'/photos',jpg,uploaded.requestId);assert.equal(duplicated.status,201);assert.equal(duplicated.body.duplicate,true);
 assert.equal(duplicated.body.photo_id,uploaded.body.photo_id);
 const photoId=uploaded.body.photo_id;
 assert.equal((await f.call('/v1/g/'+event.slug,undefined,'')).body.total,0);
 const queue=await f.call('/v1/events/'+event.id+'/guest-submissions');assert.equal(queue.status,200);assert.equal(queue.body.photos.length,1);
 assert.equal(queue.body.photos[0].moderation,'pending');
 const thumbs=await fetch(f.base+'/v1/g/'+event.slug+'/photos/'+photoId+'/thumb');assert.equal(thumbs.status,404);
 let x=await f.call('/v1/events/'+event.id+'/guest-submissions/'+photoId+'/moderate',{decision:'approve_album'});assert.equal(x.status,200,JSON.stringify(x));
 assert.equal((await f.call('/v1/g/'+event.slug,undefined,'')).body.total,1);
 let audience=await f.call('/v1/events/'+event.id+'/audiences');assert.equal(audience.status,200);assert.equal(audience.body.album_enabled,true);
 const albumOff=await f.call('/v1/events/'+event.id+'/audiences',{album_enabled:false,revision:audience.body.album_revision});assert.equal(albumOff.status,200);
 assert.equal((await f.call('/v1/g/'+event.slug,undefined,'')).status,404);
 assert.equal((await fetch(f.base+'/g/'+event.slug)).status,404);
 assert.equal((await fetch(f.base+'/v1/g/'+event.slug+'/photos/'+photoId+'/thumb')).status,404);
 assert.equal((await f.call('/v1'+link,undefined,'')).status,200,'Guest intake is independent from album');
 const pres=await f.call('/v1/events/'+event.id+'/presentation');assert.equal(pres.status,200,JSON.stringify(pres));
 assert.equal(albumOff.body.slideshow_enabled,false);
 await f.restart();
 assert.equal((await f.call('/v1/events/'+event.id+'/audiences')).body.album_enabled,false);
 assert.equal((await f.call('/v1/events/'+event.id+'/guest-submissions')).body.photos.length,1);
 const turnedOff=await f.call('/v1/events/'+event.id+'/guest-upload',{enabled:false,revision:disabled.body.revision});assert.equal(turnedOff.status,200,JSON.stringify(turnedOff));
 assert.equal((await f.call('/v1'+link,undefined,'')).status,404);
 const bad=await guestPost(f,'/v1'+link+'/photos',jpg);assert.equal(bad.status,404);
 const rotated=await f.call('/v1/events/'+event.id+'/guest-upload',{enabled:true,revision:turnedOff.body.revision,rotate:true});assert.equal(rotated.status,200);
 assert.notEqual(rotated.body.guest_upload_path,link);
 assert.equal((await f.call('/v1'+link,undefined,'')).status,404);
 }finally{await f.close();}
});
