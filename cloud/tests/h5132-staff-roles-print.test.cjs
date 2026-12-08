'use strict';
const test=require('node:test'),assert=require('node:assert/strict');
const {fixture}=require('./h5-fixture.cjs');
test('H5.13.2 event-scoped Admin Lite token can pair/re-pair without gaining global Admin or print privileges',async()=>{
 const f=await fixture();try{
 const event=f.event,d=await f.enroll();
 const grant=await f.call('/v1/events/'+event.id+'/admin-lite-grants',{label:'Staff lead',permissions:['pairing','print_monitor'],hours:12});
 assert.equal(grant.status,201,JSON.stringify(grant));const t=grant.body.token;
 assert.ok(t.length>32);assert.equal((await f.call('/v1/events',undefined,t)).status,401,'Global Admin key not delegated');
 assert.equal((await f.call('/v1/events/'+event.id+'/status',undefined,t)).status,401);
 assert.equal((await f.call('/v1/events/'+event.id+'/audiences',{album_enabled:false,revision:1},t)).status,401);
 assert.equal((await f.call('/v1/events/'+event.id+'/admin-lite-grants',undefined,t)).status,401);
 const scoped=await f.call('/v1/admin-lite/events',undefined,t);assert.equal(scoped.status,200);assert.equal(scoped.body.length,1);assert.equal(scoped.body[0].id,event.id);
 assert.equal((await f.call('/v1/admin-lite/events/'+event.id+'/state',undefined,t)).status,200);
 assert.equal((await f.call('/v1/admin-lite/events/'+event.id+'/print-monitor',undefined,t)).status,200);
 assert.equal((await f.call('/v1/admin-lite/events/'+event.id+'/guest-submissions',undefined,t)).status,403);
 const pair=await f.call('/v1/admin-lite/events/'+event.id+'/pairings',{kind:'phone',label:'Staff extra',origin:'https://test.example.invalid',permissions:{}},t);
 assert.equal(pair.status,201,JSON.stringify(pair));assert.match(pair.body.pairing_url,/#/);
 assert.equal((await f.call('/v1/admin-lite/events/'+event.id+'/pairings',{kind:'station',label:'Fake print station',origin:'https://test.example.invalid',permissions:{}},t)).status,403);
 assert.equal((await f.call('/v1/admin-lite/events/'+event.id+'/pairings',{kind:'phone',label:'Fake print staff',origin:'https://test.example.invalid',permissions:{print:true}},t)).status,403);
 const claim=await f.claim(pair.body);assert.equal(claim.response.status,200);
 assert.equal((await f.call('/v1/admin-lite/pairings/'+pair.body.id+'/approve',{code:claim.response.body.code},t)).status,200);
 const newPhone=(await f.call('/v1/pairings/'+pair.body.id+'/status',undefined,claim.secret)).body;
 assert.notEqual(newPhone.entity_id,d.id);
 const again=await f.call('/v1/admin-lite/events/'+event.id+'/pairings',{kind:'phone',label:'Test phone',origin:'https://test.example.invalid',permissions:{},replace_device_id:d.id},t);
 assert.equal(again.status,201);const challenge=await f.claim(again.body);assert.equal(challenge.response.status,200);
 assert.equal((await f.call('/v1/admin-lite/pairings/'+again.body.id+'/approve',{code:challenge.response.body.code},t)).status,200);
 assert.equal((await f.call('/v1/pairings/'+again.body.id+'/status',undefined,challenge.secret)).body.entity_id,d.id,'original photographer identity preserved');
 const future=await f.call('/v1/events',{name:'Other event',policy:'review'});assert.equal(future.status,201);
 assert.equal((await f.call('/v1/admin-lite/events/'+future.body.id+'/pairings',undefined,t)).status,403);
 await f.restart();assert.equal((await f.call('/v1/admin-lite/events',undefined,t)).status,200);
 const revoked=await f.call('/v1/admin-lite-grants/'+grant.body.id+'/revoke',{});assert.equal(revoked.status,200);
 assert.equal((await f.call('/v1/admin-lite/events',undefined,t)).status,401);
 assert.equal((await f.call('/v1/events/'+event.id+'/status')).status,200,'global Admin remains valid');
 }finally{await f.close();}
});
test('H5.13.2 print state classifications demand operator review for uncertain physical output',()=>{
 const r=require('../src/print-reliability.cjs');
 assert.equal(r.classify('submitting'),'OPERATOR_REVIEW_PAPER');
 assert.equal(r.classify('submitted_unconfirmed'),'OPERATOR_REVIEW_PAPER');
 assert.equal(r.classify('outcome_unknown'),'OPERATOR_REVIEW_PAPER');
 assert.equal(r.classify('failed_before_submit'),'SAFE_MANUAL_DECISION');
});
