'use strict';
const test=require('node:test'),assert=require('node:assert/strict'),crypto=require('node:crypto');
const {fixture}=require('./h5-fixture.cjs');
test('H5.14 unifies multi-photographer receipts, status staleness, guest moderation, printer and redacted persistent checkpoints',async()=>{
 const f=await fixture();try{
 const a=await f.enroll(),b=await f.enroll();
 const live=await f.call('/v1/device/heartbeat',{received:10,uploaded:8,queued:2,blocked:0,candidates:0,pending_assignments:1},a.token);assert.equal(live.status,200);
 const token=await f.call('/v1/devices/'+b.id+'/camera-gateway-tokens',{label:'Nikon camera gateway'});assert.equal(token.status,201);
 let state=await f.call('/v1/events/'+f.event.id+'/ops-live');assert.equal(state.status,200,JSON.stringify(state));assert.equal(state.body.counts.photographers,2);
 assert.equal(state.body.counts.phone_recent,1);assert.equal(state.body.photographers.find(x=>x.id===a.id).queued,2);
 assert.equal(state.body.photographers.find(x=>x.id===b.id).state,'NO_HEARTBEAT');
 assert.equal(state.body.camera_gateways.length,1);assert.equal(state.body.camera_gateways[0].connected_recently,false);
 assert.equal(state.body.counts.guest_moderation_pending,0);
 assert.equal(state.body.counts.public_album_visible,true);assert.equal(state.body.counts.public_slideshow_enabled,false);
 assert.ok(state.body.attention.some(x=>x.kind==='STALE_PHONE'));
 const secret=token.body.token;
 const redacted=await f.call('/v1/events/'+f.event.id+'/ops-diagnostics');assert.equal(redacted.status,200);
 const body=JSON.stringify(redacted.body);assert.ok(!body.includes(secret));assert.ok(!body.includes(a.id));assert.ok(!body.includes(b.id));assert.ok(!body.includes(f.event.id));
 assert.equal(redacted.body.photographers.length,2);
 assert.equal((await f.call('/v1/events/'+f.event.id+'/ops-live',undefined,a.token)).status,401,'not available to photographer bearer token');
 const cp=await f.call('/v1/events/'+f.event.id+'/ops-checkpoints',{note:'Initial staging'});assert.equal(cp.status,201,JSON.stringify(cp));
 assert.equal((await f.call('/v1/events/'+f.event.id+'/ops-checkpoints',{note:'Too soon'})).status,429);
 const history=await f.call('/v1/events/'+f.event.id+'/ops-checkpoints');assert.equal(history.status,200);assert.equal(history.body.checkpoints.length,1);
 assert.equal(history.body.checkpoints[0].note,'Initial staging');
 assert.ok(!JSON.stringify(history.body).includes(secret));
 await f.restart();assert.equal(f.app.store.one('PRAGMA user_version').user_version,18);
 assert.equal((await f.call('/v1/events/'+f.event.id+'/ops-checkpoints')).body.checkpoints[0].id,cp.body.id);
 assert.equal((await f.call('/v1/device/summary',undefined,a.token)).status,200,'existing phone auth and queues survive migration');
 assert.equal((await f.call('/v1/devices/'+b.id+'/camera-gateway-tokens')).body.tokens[0].id,token.body.token_id);
 }finally{await f.close();}
});
test('rebased monitor counts full-event print backlog beyond 100 and distinguishes cloud held jobs, redacted mode and reservation totals',async()=>{const f=await fixture();try{const {st,dev}=await f.ready(),b=await f.jpeg(),s=f.app.store;assert.equal((await f.call('/v1/station/heartbeat',{revision:s.one('SELECT revision FROM print_stations WHERE id=?',st.id).revision,profiles:[f.profile],endpoint:'https://192.168.10.20:54173',certificate_sha256:'a'.repeat(64),paused:false,queue_mode:'rehearsal'},st.token)).status,200);for(let i=0;i<125;i++){const j=f.job(st,dev,b),state=i<110?'submitted_unconfirmed':'ready';s.run('INSERT INTO print_jobs(id,event_id,device_id,station_id,spec,spec_hash,state,asset_ready,submission_irreversible,asset_reserved,created,updated) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)',j.id,j.event_id,j.device_id,j.station_id,JSON.stringify(j),require('../shared/print-protocol.cjs').fingerprint(j),state,1,Number(i<110),b.length,i+1,i+1);}const m=(await f.call('/v1/events/'+f.event.id+'/ops-live')).body;assert.equal(m.print_uncertain_count,110);assert.equal(m.stations[0].cloud_physical_held,15);assert.equal(m.stations[0].queue_counts.submitted_unconfirmed,110);assert.equal(m.stations[0].queue_mode,'rehearsal');assert.equal(m.print_cache.reserved_or_retained_bytes,b.length*125);assert.ok(m.print_operator_attention.length<=100);assert.ok(m.attention.some(x=>x.kind==='PRINT_UNCERTAIN'&&x.message.includes('110')));const d=(await f.call('/v1/events/'+f.event.id+'/ops-diagnostics')).body;assert.equal(d.print_uncertain_count,110);assert.equal(d.stations[0].cloud_physical_held,15);assert.ok(!JSON.stringify(d).includes(st.id));const other=(await f.call('/v1/events',{name:'Other',policy:'review'})).body;assert.equal((await f.call('/v1/events/'+other.id+'/ops-live')).body.print_uncertain_count,0);}finally{await f.close();}});
