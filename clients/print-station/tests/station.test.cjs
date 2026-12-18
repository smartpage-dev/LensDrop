'use strict';
const test=require('node:test'),assert=require('node:assert/strict'),fs=require('node:fs'),os=require('node:os'),path=require('node:path'),https=require('node:https'),crypto=require('node:crypto'),{execFileSync}=require('node:child_process');
const {createStation}=require('../src/station.cjs'),{fixture,P}=require('../../../cloud/tests/h5-fixture.cjs');
async function setup(extra={}){const cloud=await fixture(),root=fs.mkdtempSync(path.join(os.tmpdir(),'lensdrop-station-')),{st,dev}=await (async()=>{if(extra.simulation!==false&&!extra.legacy){Object.assign(cloud.profile,{id:'sim-'+'a'.repeat(24),label:'Simulation - 4x6'});}return cloud.ready();})();
execFileSync('openssl',['req','-x509','-newkey','rsa:2048','-nodes','-keyout',path.join(root,'station-key.pem'),'-out',path.join(root,'station-cert.pem'),'-days','2','-subj','/CN=localhost','-addext','subjectAltName=IP:127.0.0.1'],{stdio:'ignore'});
const cert=fs.readFileSync(path.join(root,'station-cert.pem')),secret=crypto.randomBytes(32).toString('hex');let station;
const cfg={cloud:cloud.base,token:st.token,station_id:st.id,event_id:cloud.event.id,label:'Test station',public_key:st.print_public_key,profiles:[{...cloud.profile,printer:extra.simulation===false||extra.legacy?'TEST-NOT-REAL':'LENSDROP_SIMULATION'}],endpoint:'https://192.168.10.20:54173',paused:false,simulation:true,testLoopback:true,...extra};
async function start(){station=createStation({root,config:cfg,save:()=>{},lanPort:0,uiPort:0,lanHost:'127.0.0.1',noTimers:true,freeReserve:0,printTimeoutMs:extra.printTimeoutMs,queueResumeWaitMs:extra.queueResumeWaitMs,...(extra.print?{print:extra.print}:{})});await station.start();}
await start();await station.sync();
const grant=(await cloud.call('/v1/device/print-grant',{station_id:st.id,auth_hash:P.hash(secret)},dev.token)).body.grant;
async function local(route,body,headers={}){let bytes;if(body!==undefined)bytes=Buffer.isBuffer(body)?body:Buffer.from(JSON.stringify(body));const h={Authorization:'Bearer '+secret,'X-LensDrop-Grant':grant,...headers};if(bytes){h['Content-Type']=Buffer.isBuffer(body)?'application/octet-stream':'application/json';h['Content-Length']=bytes.length;}return new Promise((resolve,reject)=>{const req=https.request({agent:false,hostname:'127.0.0.1',port:station.lan.address().port,path:route,method:body===undefined?'GET':'POST',ca:cert,headers:h},r=>{const parts=[];r.on('data',b=>parts.push(b));r.on('end',()=>{try{resolve({status:r.statusCode,body:JSON.parse(Buffer.concat(parts))});}catch(e){reject(e);}});});req.setTimeout(15000,()=>req.destroy(Error('test_local_request_timeout')));req.on('error',reject);req.end(bytes);});}
async function ui(route,body,auth=station.uiSecret){const r=await fetch('http://127.0.0.1:'+station.ui.address().port+route,{method:body===undefined?'GET':'POST',headers:{'X-Station-UI':auth,'Content-Type':'application/json'},body:body===undefined?undefined:JSON.stringify(body)});return {status:r.status,body:await r.json()};}
async function upload(j,b){let r=await local('/v1/print/jobs',j);assert.equal(r.status,201,JSON.stringify(r));for(let n=0;n<b.length;n+=P.CHUNK){const part=b.subarray(n,n+P.CHUNK);r=await local('/v1/print/jobs/'+j.id+'/chunks?offset='+n,part,{'X-Chunk-SHA256':P.hash(part)});assert.equal(r.status,200,JSON.stringify(r));}r=await local('/v1/print/jobs/'+j.id+'/complete',{});assert.equal(r.status,200,JSON.stringify(r));return r;}
return {cloud,root,st,dev,cert,grant,secret,cfg,local,ui,upload,get station(){return station;},restart:async()=>{await station.close();await start();},close:async()=>{await station.close();await cloud.close();fs.rmSync(root,{recursive:true,force:true});}};
}
function t(name,fn,extra={}){test('H5 station '+name,async()=>{const f=await setup(extra);try{await fn(f);}finally{await f.close();}});}
t('LAN requires a valid signed grant and scoped secret; local Admin uses another secret',async f=>{assert.equal((await f.local('/v1/info')).status,200);assert.equal((await f.local('/v1/info',undefined,{Authorization:'Bearer '+'a'.repeat(64)})).status,401);assert.equal((await f.local('/v1/info',undefined,{'X-LensDrop-Grant':'tampered'})).status,401);assert.equal((await f.ui('/api/status',undefined,'wrong')).status,401);const s=(await f.ui('/api/status')).body;assert.ok(!JSON.stringify(s).includes(f.st.token));});
t('direct upload verifies checksum then simulation marks a clearly nonphysical outcome',async f=>{const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b);assert.equal((await f.upload(j,b)).body.state,'ready');await f.station.spool();assert.equal(f.station.ledger.get(j.id).state,'simulated');});
t('the same job repeated across LAN and cloud produces only one ledger entry and one outcome',async f=>{const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b);await f.upload(j,b);await f.cloud.uploadPrint(j,b,f.dev);await f.station.sync();await f.station.spool();await f.station.sync();await f.station.spool();assert.equal(f.station.ledger.count(),1);assert.equal((await f.cloud.call('/v1/device/print-jobs/'+j.id,undefined,f.dev.token)).body.state,'simulated');});
t('cloud-only route downloads the exact private file and never publishes it',async f=>{const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b);await f.cloud.uploadPrint(j,b,f.dev);await f.station.sync();assert.equal(f.station.ledger.get(j.id).state,'ready');assert.equal(P.hash(fs.readFileSync(f.station.ledger.asset(j.id))),j.sha256);await f.station.spool();assert.equal(f.station.ledger.get(j.id).state,'simulated');assert.equal(f.cloud.app.store.one('SELECT count(*) n FROM photos').n,0);});
t('lost LAN acknowledgement then cloud fallback reconciles the existing accepted job',async f=>{const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b);await f.upload(j,b);await f.cloud.call('/v1/device/print-jobs',j,f.dev.token);await f.station.sync();assert.equal((await f.cloud.call('/v1/device/print-jobs/'+j.id,undefined,f.dev.token)).body.state,'ready');await f.station.spool();await f.station.sync();assert.equal(f.station.ledger.count(),1);assert.equal((await f.cloud.call('/v1/device/print-jobs/'+j.id,undefined,f.dev.token)).body.state,'simulated');});
t('partial LAN transfer followed by cloud image delivery replaces only the matching source',async f=>{const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b);await f.local('/v1/print/jobs',j);await f.local('/v1/print/jobs/'+j.id+'/chunks?offset=0',b.subarray(0,100),{'X-Chunk-SHA256':P.hash(b.subarray(0,100))});await f.station.sync();assert.equal((await f.cloud.uploadPrint(j,b,f.dev)).status,200);await f.station.sync();assert.equal(f.station.ledger.get(j.id).state,'ready');assert.equal(f.station.ledger.get(j.id).offset,b.length);});
t('identity reuse with different copies is rejected, not treated as an intentional reprint',async f=>{const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b);await f.local('/v1/print/jobs',j);assert.equal((await f.local('/v1/print/jobs',{...j,copies:2})).body.error,'print_job_identity_conflict');assert.equal(f.station.ledger.count(),1);});
t('checksum failures do not advance the durable offset',async f=>{const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b);await f.local('/v1/print/jobs',j);assert.equal((await f.local('/v1/print/jobs/'+j.id+'/chunks?offset=0',b,{'X-Chunk-SHA256':'0'.repeat(64)})).status,422);assert.equal(f.station.ledger.get(j.id).offset,0);});
t('restart resumes a partial image and discards a noncommitted trailing write',async f=>{const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b);await f.local('/v1/print/jobs',j);await f.local('/v1/print/jobs/'+j.id+'/chunks?offset=0',b.subarray(0,100),{'X-Chunk-SHA256':P.hash(b.subarray(0,100))});fs.appendFileSync(f.station.ledger.asset(j.id),'crash-tail');await f.restart();assert.equal((await f.local('/v1/print/jobs/'+j.id)).body.offset,100);assert.equal((await f.local('/v1/print/jobs/'+j.id+'/chunks?offset=100',b.subarray(100),{'X-Chunk-SHA256':P.hash(b.subarray(100))})).status,200);assert.equal((await f.local('/v1/print/jobs/'+j.id+'/complete',{})).body.state,'ready');});
t('restart after submission boundary becomes unknown and never automatically reprints',async f=>{const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b);await f.upload(j,b);f.station.ledger.state(j.id,'submitting');await f.restart();await f.station.spool();assert.equal(f.station.ledger.get(j.id).state,'outcome_unknown');assert.equal((await f.ui('/api/job-action',{id:j.id,action:'retry'})).status,409);});
t('confirmed finish clears image cache only after cloud acknowledgement; dedupe tombstone remains',async f=>{const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b);await f.upload(j,b);await f.station.spool();assert.equal((await f.ui('/api/cleanup',{})).body.removed_files,0);await f.station.sync();assert.equal((await f.ui('/api/cleanup',{})).body.removed_files,1);assert.equal(fs.existsSync(f.station.ledger.asset(j.id)),false);assert.equal((await f.local('/v1/print/jobs',j)).body.state,'simulated');assert.equal(f.station.ledger.count(),1);});
t('physical mode toggled later cannot turn a queued simulation into a real print',async f=>{const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b);await f.upload(j,b);f.cfg.simulation=false;f.station.config.simulation=false;await f.station.spool();assert.equal(f.station.ledger.get(j.id).state,'simulated');});
t('pause prevents submission while retaining ready data',async f=>{const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b);await f.upload(j,b);f.station.config.paused=true;await f.station.spool();assert.equal(f.station.ledger.get(j.id).state,'ready');});
t('expired accepted authorization waits for renewal instead of submitting',async f=>{const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b);await f.upload(j,b);f.station.ledger.db.prepare('UPDATE jobs SET expires=0 WHERE id=?').run(j.id);await f.station.spool();assert.equal(f.station.ledger.get(j.id).state,'authorization_expired');});
t('online revocation stops station execution and local intake',async f=>{await f.cloud.call('/v1/stations/'+f.st.id+'/revoke',{});await f.station.sync();assert.equal((await f.ui('/api/status')).body.revoked,true);assert.equal((await f.local('/v1/info')).status,503);});
t('revoked photographer cannot submit after permissions refresh',async f=>{await f.cloud.call('/v1/pairings/'+f.dev.invite.id+'/revoke',{});await f.station.sync();assert.equal((await f.local('/v1/info')).body.error,'device_revoked');});
t('a different owner grant cannot inspect or complete an existing job',async f=>{const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b);await f.local('/v1/print/jobs',j);const g=P.verify(f.grant,f.cloud.app.store.printPublicKey);g.device_id=crypto.randomUUID();const grant=P.sign(g,f.cloud.app.store.printPrivateKey);f.station.config.permissions.push({id:g.device_id,print:true,station_id:f.st.id,max_copies:1});assert.equal((await f.local('/v1/print/jobs/'+j.id,undefined,{'X-LensDrop-Grant':grant})).status,403);});
t('unsubmitted cancel cannot be reversed by transport retry',async f=>{const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b);await f.upload(j,b);assert.equal((await f.ui('/api/job-action',{id:j.id,action:'cancel'})).status,200);await f.station.spool();assert.equal((await f.local('/v1/print/jobs',j)).body.state,'cancelled');});
t('station profile edit requires a revision and existing job captures original printer mapping',async f=>{const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b);await f.local('/v1/print/jobs',j);const profile={...f.station.config.profiles[0],printer:'DIFFERENT'};assert.equal((await f.ui('/api/settings',{paused:true,simulation:true,endpoint:'https://192.168.10.20:54173',profiles:[profile]})).status,409);profile.revision=2;assert.equal((await f.ui('/api/settings',{paused:true,simulation:true,endpoint:'https://192.168.10.20:54173',profiles:[profile]})).status,200);assert.equal(JSON.parse(f.station.ledger.get(j.id).profile).printer,'TEST-NOT-REAL');},{legacy:true});
t('public LAN cannot access local dashboard API',async f=>{assert.equal((await f.local('/api/status')).status,404);});
// A callback replaces ONLY the hardware driver, not networking, ledger, or reconciliation.
test('H5 driver boundary is called once for duplicate deliveries; actual hardware is not exercised',async()=>{let calls=0;const f=await setup({simulation:false,print:async()=>{calls++;}});try{const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b);await f.upload(j,b);await f.station.spool();await f.cloud.uploadPrint(j,b,f.dev);await f.station.sync();await f.station.spool();assert.equal(calls,1);assert.equal(f.station.ledger.get(j.id).state,'submitted_unconfirmed');}finally{await f.close();}});
test('H5 uncertain driver callback is never blindly repeated',async()=>{let calls=0;const f=await setup({simulation:false,print:async()=>{calls++;throw Error('uncertain');}});try{const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b);await f.upload(j,b);await f.station.spool();await f.station.spool();assert.equal(calls,1);assert.equal(f.station.ledger.get(j.id).state,'outcome_unknown');}finally{await f.close();}});

t('a refreshed valid grant can renew an expired ready job without changing identity or profile',async f=>{const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b);await f.upload(j,b);f.station.ledger.db.prepare('UPDATE jobs SET expires=0 WHERE id=?').run(j.id);await f.station.spool();assert.equal(f.station.ledger.get(j.id).state,'authorization_expired');assert.equal((await f.local('/v1/print/jobs/'+j.id)).status,200);assert.ok(f.station.ledger.get(j.id).expires>Date.now());await f.station.spool();assert.equal(f.station.ledger.get(j.id).state,'authorization_expired');assert.equal((await f.ui('/api/job-action',{id:j.id,action:'retry'})).status,200);await f.station.spool();assert.equal(f.station.ledger.get(j.id).state,'simulated');});
t('local configuration rejects a public hostname that only resembles a private address',async f=>{assert.equal((await f.ui('/api/settings',{paused:true,simulation:true,endpoint:'https://192.168.attacker.invalid:54173',profiles:f.station.config.profiles})).status,400);});

t('H5.2 printer preset list is authenticated and does not modify existing settings',async f=>{assert.equal((await f.ui('/api/printer-presets',undefined,'bad')).status,401);const r=await f.ui('/api/printer-presets');assert.equal(r.body.presets.length,10);assert.deepEqual(r.body.presets.slice(0,3).map(x=>x.id),["cp9550-photo-4x6","cp9550-strip-pair-auto","cp9550-strip-pair-manual"]);assert.equal(f.station.config.profiles[0].printer,'TEST-NOT-REAL');},{legacy:true});
t('H5.2 retired profile revision cannot be reused',async f=>{const p=f.station.config.profiles[0];const body={paused:true,simulation:true,endpoint:'https://192.168.10.20:54173'};assert.equal((await f.ui('/api/settings',{...body,profiles:[]})).status,200);assert.equal((await f.ui('/api/settings',{...body,profiles:[p]})).body.error,'retired_profile_revision_must_increase');assert.equal((await f.ui('/api/settings',{...body,profiles:[{...p,revision:p.revision+1}]})).status,200);},{legacy:true});
t('H5.2 a saved driver snapshot stays private and is copied into accepted job',async f=>{const raw=Buffer.alloc(240);raw.writeUInt16LE(220,68);raw.writeUInt16LE(20,70);const s={schema:1,printer:'CP9550 test queue',driver_name:'MITSUBISHI CP9550DW',driver_fingerprint:'a'.repeat(64),paper_name:'10x15',raw_kind:256,width_hundredths:400,height_hundredths:600,landscape:false,devmode_base64:raw.toString('base64'),sha256:P.hash(raw)};
 const p={id:'cp9550-strip-pair-auto',revision:1,label:'Pair auto - 1 copy = 2 strips',fit:'contain',width_hundredths:400,height_hundredths:600,printer:s.printer,model:'Mitsubishi CP9550DW',layout:'strip_pair',cut:'driver_multicut',driver_snapshot:s,driver_mode_confirmed:true};
 assert.equal((await f.ui('/api/settings',{paused:false,simulation:true,endpoint:'https://192.168.10.20:54173',profiles:[p]})).status,200);await f.station.sync();
 const g=P.verify(f.grant,f.cloud.app.store.printPublicKey);g.profiles=P.profiles([p]);const grant=P.sign(g,f.cloud.app.store.printPrivateKey);
 const b=await f.cloud.jpeg(),j={...f.cloud.job(f.st,f.dev,b),profile_id:p.id,profile_revision:1};
 assert.equal((await f.local('/v1/print/jobs',j,{'X-LensDrop-Grant':grant})).status,201);
 const captured=JSON.parse(f.station.ledger.get(j.id).profile);assert.deepEqual(captured.driver_snapshot,s);assert.equal(captured.simulation,false);
 const publicInfo=await f.local('/v1/info',undefined,{'X-LensDrop-Grant':grant});assert.ok(!JSON.stringify(publicInfo.body).includes(s.devmode_base64));
 assert.equal((await f.ui('/api/settings',{paused:true,simulation:true,endpoint:'https://192.168.10.20:54173',profiles:[{...p,revision:2,driver_snapshot:{...s,driver_fingerprint:'b'.repeat(64)}}]})).status,200);
 assert.equal(JSON.parse(f.station.ledger.get(j.id).profile).driver_snapshot.driver_fingerprint,s.driver_fingerprint);
},{legacy:true});

// H5.4 repair regressions invert the independently reproduced failure assertions.
t('H5.4 expired head is quarantined while later eligible work executes once',async f=>{
 const b=await f.cloud.jpeg(),old=f.cloud.job(f.st,f.dev,b),fresh=f.cloud.job(f.st,f.dev,b);await f.upload(old,b);await f.upload(fresh,b);
 f.station.ledger.db.prepare('UPDATE jobs SET expires=0,created=1 WHERE id=?').run(old.id);await f.station.spool();await f.station.spool();await f.station.spool();
 assert.equal(f.station.ledger.get(old.id).state,'authorization_expired');assert.equal(f.station.ledger.get(fresh.id).state,'simulated');assert.equal((await f.local('/v1/print/jobs',old)).body.state,'authorization_expired');
 await f.station.sync();assert.equal((await f.cloud.call('/v1/device/print-jobs/'+old.id,undefined,f.dev.token)).body.state,'authorization_expired');
});
t('H5.4 full image quota does not block a LAN receipt or fetching existing cloud work',async f=>{
 const b=await f.cloud.jpeg(),local=f.cloud.job(f.st,f.dev,b),remote=f.cloud.job(f.st,f.dev,b);await f.cloud.uploadPrint(remote,b,f.dev);f.cloud.app.store.printStorageLimits={event:b.length,device:b.length,global:b.length};await f.upload(local,b);await f.station.sync();
 assert.ok(f.station.ledger.get(local.id).reported>0);assert.equal(f.station.ledger.get(remote.id).state,'ready');assert.equal(f.cloud.app.store.one('SELECT asset_reserved n FROM print_jobs WHERE id=?',local.id).n,0);
});
t('H5.4 a failed individual receipt backs off but unrelated cloud work is fetched',async f=>{
 const b=await f.cloud.jpeg(),local=f.cloud.job(f.st,f.dev,b),remote=f.cloud.job(f.st,f.dev,b);await f.upload(local,b);await f.cloud.uploadPrint(remote,b,f.dev);
 // Simulate a conflicting historical cloud identity, not a network or authentication bypass.
 const conflict={...local,copies:2};assert.equal((await f.cloud.call('/v1/station/jobs/report',{job:conflict,state:'ready',revision:1},f.st.token)).status,200);
 await f.station.sync();let r=f.station.ledger.get(local.id);assert.equal(r.reported,0);assert.equal(r.report_failures,1);assert.ok(r.report_next>Date.now());assert.equal(f.station.ledger.get(remote.id).state,'ready');assert.match((await f.ui('/api/status')).body.connection,/receipt/);
 await f.station.sync();assert.equal(f.station.ledger.get(local.id).report_failures,1);await f.restart();assert.equal(f.station.ledger.get(local.id).report_failures,1);assert.equal(f.station.ledger.get(local.id).state,'ready');
});
t('H5.4 invalid station authentication still pauses globally; it is not ignored as one receipt error',async f=>{
 await f.cloud.call('/v1/stations/'+f.st.id+'/revoke',{});await f.station.sync();assert.equal(f.station.config.paused,true);assert.equal((await f.ui('/api/status')).body.revoked,true);
});
t('H5.4 expired job cannot be retried under revoked or changed-profile authority',async f=>{
 const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b);await f.upload(j,b);f.station.ledger.db.prepare('UPDATE jobs SET expires=0 WHERE id=?').run(j.id);await f.station.spool();
 assert.equal((await f.ui('/api/job-action',{id:j.id,action:'retry'})).status,409);
 await f.station.sync();f.station.config.permissions=[];assert.equal((await f.ui('/api/job-action',{id:j.id,action:'retry'})).status,403);assert.equal(f.station.ledger.get(j.id).state,'authorization_expired');
});
t('H5.4 changed profile is quarantined before driver submission',async f=>{
 const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b);await f.upload(j,b);f.station.config.profiles[0].revision=9;await f.station.spool();assert.equal(f.station.ledger.get(j.id).state,'failed_before_submit');assert.equal(f.station.ledger.get(j.id).attention,'profile_changed_reselect');
});
test('H5.4 watchdog timeout pauses and preserves unknown result even after late native success',async()=>{
 let calls=0,finish;const f=await setup({simulation:false,printTimeoutMs:30,print:()=>{calls++;return new Promise(r=>{finish=r;});}});
 try{const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b);await f.upload(j,b);await f.station.spool();assert.equal(calls,1);assert.equal(f.station.ledger.get(j.id).state,'outcome_unknown');assert.equal(f.station.ledger.get(j.id).attention,'native_print_timeout');assert.equal(f.station.config.paused,true);
 finish();await new Promise(r=>setTimeout(r,20));assert.equal(f.station.ledger.get(j.id).state,'outcome_unknown');await f.station.spool();assert.equal(calls,1);assert.equal((await f.ui('/api/job-action',{id:j.id,action:'retry'})).status,409);await f.restart();assert.equal(f.station.ledger.get(j.id).state,'outcome_unknown');
 }finally{await f.close();}
});
test('H5.4 watchdog late native rejection is handled and never causes a second print',async()=>{
 let fail,calls=0;const f=await setup({simulation:false,printTimeoutMs:30,print:()=>{calls++;return new Promise((r,x)=>{fail=x;});}});
 try{const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b);await f.upload(j,b);await f.station.spool();fail(Error('late driver failure'));await new Promise(r=>setTimeout(r,20));await f.station.spool();assert.equal(calls,1);assert.equal(f.station.ledger.get(j.id).state,'outcome_unknown');}finally{await f.close();}
});
t('H5.4 additive ledger upgrade preserves legacy jobs and completes missing metadata columns',async f=>{
 const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b);await f.upload(j,b);
 f.station.ledger.db.exec('ALTER TABLE jobs DROP COLUMN report_failures; ALTER TABLE jobs DROP COLUMN report_error; ALTER TABLE jobs DROP COLUMN attention;');await f.restart();
 const r=f.station.ledger.get(j.id);assert.equal(r.state,'ready');assert.equal(r.report_failures,0);assert.equal(r.report_error,'');assert.equal(r.attention,'');assert.equal(r.spec,JSON.stringify(j));
});

// H5.5 staff access is local-authenticated AND cloud-scoped; no guest print trigger.
async function staffPhoto(f){const b=await f.cloud.jpeg(),uid=crypto.randomUUID();let r=await f.cloud.call('/v1/uploads',{client_id:uid,filename:'STAFF.JPG',size:b.length,sha256:P.hash(b),archive_private:true},f.dev.token);assert.equal(r.status,201);const id=r.body.upload_id;const c=await fetch(f.cloud.base+'/v1/uploads/'+id+'/chunks?offset=0',{method:'POST',headers:{Authorization:'Bearer '+f.dev.token,'Content-Type':'application/octet-stream','X-Chunk-SHA256':P.hash(b)},body:b});await c.text();assert.equal(c.status,200);r=await f.cloud.call('/v1/uploads/'+id+'/complete',{},f.dev.token);assert.equal(r.status,200);return {photo:r.body.receipt.photo_id,bytes:b};}
async function enableStaff(f){assert.equal((await f.cloud.call('/v1/events/'+f.cloud.event.id+'/stations/'+f.st.id+'/staff-desk',{enabled:true,max_copies:1})).status,200);}
function staffSpec(f,photo){return {id:crypto.randomUUID(),photo_id:photo,station_id:f.st.id,profile_id:f.cloud.profile.id,profile_revision:1,copies:1,delivery_id:null,reprint_of:null};}
t('H5.5 staff proxy requires BOTH loopback secret and explicit cloud station permission',async f=>{assert.equal((await f.ui('/api/staff/config',undefined,'wrong')).status,401);assert.equal((await f.ui('/api/staff/config')).status,403);await enableStaff(f);assert.equal((await f.ui('/api/staff/config')).status,200);assert.equal((await f.ui('/api/staff/arbitrary-admin-route',{})).status,404);});
t('H5.5 staff order reaches the SAME native ledger via cloud and simulates once',async f=>{const x=await staffPhoto(f);await enableStaff(f);const b=staffSpec(f,x.photo),r=await f.ui('/api/staff/orders',b);assert.equal(r.status,200,JSON.stringify(r));assert.equal(r.body.job.state,'ready');await f.station.sync();assert.equal(f.station.ledger.get(b.id).state,'ready');assert.equal(P.hash(fs.readFileSync(f.station.ledger.asset(b.id))),P.hash(x.bytes));await f.station.spool();await f.station.sync();assert.equal((await f.ui('/api/staff/orders',b)).body.job.state,'simulated');assert.equal(f.station.ledger.count(),1);assert.equal(f.cloud.app.store.one('SELECT count(*) n FROM photos').n,1);assert.equal((await f.ui('/api/staff/collect',{job_id:b.id})).status,409);});
t('H5.5 staff lookup returns its guest without starting any job',async f=>{const x=await staffPhoto(f);await enableStaff(f);const g=(await f.cloud.call('/v1/device/deliveries',{id:crypto.randomUUID(),kind:'group',label:'Guest only'},f.dev.token)).body;await f.cloud.call('/v1/device/photos/'+x.photo+'/delivery',{delivery_id:g.id},f.dev.token);const r=await f.ui('/api/staff/lookup',{reference:'https://test.example.invalid'+g.guest_path});assert.equal(r.body.photos.length,1);assert.equal(f.station.ledger.count(),0);assert.equal(f.cloud.app.store.one('SELECT count(*) n FROM print_jobs').n,0);});
t('H5.5 station streams protected photo previews only to authenticated staff',async f=>{const x=await staffPhoto(f);await enableStaff(f);const target='http://127.0.0.1:'+f.station.ui.address().port+'/api/staff/photo/'+x.photo+'/delivery';let r=await fetch(target,{headers:{'X-Station-UI':f.station.uiSecret}});const bytes=Buffer.from(await r.arrayBuffer());assert.equal(r.status,200);assert.ok(bytes.length>20);r=await fetch(target);await r.arrayBuffer();assert.equal(r.status,401);});
t('H5.5 losing cloud access does not fabricate a station-local event library',async f=>{await staffPhoto(f);await enableStaff(f);f.station.config.token='bad-token';assert.equal((await f.ui('/api/staff/photos')).status,401);assert.equal(f.station.ledger.count(),0);});
t('H5.13.2 read-only local print integrity requires loopback authentication and exposes unknown states without resend',async f=>{
 assert.equal((await f.ui('/api/print-integrity',undefined,'incorrect')).status,401);
 const bytes=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,bytes);await f.upload(j,bytes);
 f.station.ledger.state(j.id,'submitting');await f.restart();
 const before=f.station.ledger.count(),status=await f.ui('/api/print-integrity');assert.equal(status.status,200);
 assert.equal(status.body.operator_attention.length,1);assert.equal(status.body.operator_attention[0].state,'outcome_unknown');
 assert.match(status.body.warning,/No automatic/);assert.equal(f.station.ledger.count(),before);
});

test('H5.13.2.2 PDF profile publishes, creates real PDF via cloud and LAN, and reports only simulated',async()=>{
 const f=await setup();try{
 const body={action:'save',kind:'pdf',label:'4x6',width_hundredths:400,height_hundredths:600};
 assert.equal((await f.ui('/api/profiles/manager',body)).status,409);
 f.station.config.paused=true;
 const saved=await f.ui('/api/profiles/manager',body);assert.equal(saved.status,200,JSON.stringify(saved));const p=f.station.config.profiles.find(p=>p.id===saved.body.profile_id);assert.equal(p.label,'PDF test - 4x6');
 assert.equal((await f.ui('/api/profiles/test',{id:p.id})).body.state,'pdf_generated');
 const stale=await f.ui('/api/settings',{paused:true,simulation:true,endpoint:'https://192.168.1.25:54173',profiles:f.station.config.profiles.filter(x=>x.id!==p.id)});assert.equal(stale.body.error,'refresh_printer_manager_first');assert.ok(f.station.config.profiles.some(x=>x.id===p.id));
 const bad=await f.ui('/api/profiles/manager',{...body,kind:'windows',printer:'Microsoft Print to PDF'});assert.equal(bad.body.error,'virtual_queue_use_builtin_pdf');
 const other=await f.ui('/api/profiles/manager',{...body,kind:'simulation'});assert.equal(other.status,200);
 const sim=f.station.config.profiles.find(x=>x.id===other.body.profile_id);assert.equal((await f.ui('/api/profiles/test',{id:sim.id})).body.state,'simulated');
 assert.equal((await f.ui('/api/profiles/manager',{...body,label:'Edited',id:p.id})).status,200);const profile=f.station.config.profiles.find(x=>x.id===p.id);assert.equal(profile.revision,2);
 assert.equal((await f.ui('/api/profiles/manager',{...body,id:p.id,kind:'simulation'})).status,400);
 f.station.config.paused=false;await f.station.sync();
 const info=(await f.cloud.call('/v1/station/config',undefined,f.st.token)).body;assert.ok(info.station.profiles.some(x=>x.id===p.id&&x.revision===2));assert.ok(!JSON.stringify(info.station.profiles).includes('LENSDROP_PDF'));
 const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b,{profile_id:p.id,profile_revision:2,copies:2});await f.cloud.uploadPrint(j,b,f.dev);await f.station.sync();assert.equal(f.station.ledger.get(j.id).state,'ready');await f.station.spool();const row=f.station.ledger.get(j.id);assert.equal(row.state,'simulated');assert.equal(row.attention,'pdf_generated_no_paper');const out=path.join(f.root,'pdf-output',j.id+'.pdf');const bytes=fs.readFileSync(out);assert.ok(bytes.toString('latin1').includes('/MediaBox [0 0 288 432]'));assert.ok(bytes.toString('latin1').includes('/Count 2'));
 await f.station.sync();assert.equal((await f.cloud.call('/v1/device/print-jobs/'+j.id,undefined,f.dev.token)).body.state,'simulated');assert.equal((await f.ui('/api/job-action',{id:j.id,action:'confirm'})).status,409);
 const base='http://127.0.0.1:'+f.station.ui.address().port;assert.equal((await fetch(base+'/api/pdf/'+j.id)).status,401);const r=await fetch(base+'/api/pdf/'+j.id,{headers:{'X-Station-UI':f.station.uiSecret}});assert.equal(r.status,200);assert.deepEqual(Buffer.from(await r.arrayBuffer()),bytes);
 // Renew the LAN grant to authorize the newly published profile.
 const grant=(await f.cloud.call('/v1/device/print-grant',{station_id:f.st.id,auth_hash:P.hash(f.secret)},f.dev.token)).body.grant;
 const l=f.cloud.job(f.st,f.dev,b,{profile_id:p.id,profile_revision:2});const head={'X-LensDrop-Grant':grant};assert.equal((await f.local('/v1/print/jobs',l,head)).status,201);assert.equal((await f.local('/v1/print/jobs/'+l.id+'/chunks?offset=0',b,{...head,'X-Chunk-SHA256':P.hash(b)})).status,200);assert.equal((await f.local('/v1/print/jobs/'+l.id+'/complete',{},head)).status,200);await f.station.spool();assert.equal(f.station.ledger.get(l.id).attention,'pdf_generated_no_paper');
 // A lost ledger acknowledgement cannot create another PDF or overwrite an existing one.
 f.station.ledger.state(l.id,'ready');await f.station.spool();assert.equal(f.station.ledger.get(l.id).state,'simulated');assert.equal(fs.readdirSync(path.join(f.root,'pdf-output')).filter(n=>n===l.id+'.pdf').length,1);
 }finally{await f.close();}
});

// H5.13.2.3 metadata-only visibility and guided safe rehearsal.
t('paused cloud jobs are visible without receipt, download, or spool; quick resume keeps the same PDF job',async f=>{
 await f.ui('/api/queue-mode',{mode:'pause'});const saved=await f.ui('/api/profiles/manager',{action:'save',kind:'pdf',label:'4x6',width_hundredths:400,height_hundredths:600});assert.equal(saved.status,200);const p=f.station.config.profiles.find(x=>x.id===saved.body.profile_id);await f.station.sync();
 const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b,{profile_id:p.id,profile_revision:p.revision});await f.cloud.uploadPrint(j,b,f.dev);await f.station.sync();const before=(await f.ui('/api/status')).body;assert.equal(before.paused,true);assert.ok(before.published_profiles.some(x=>x.id===p.id));assert.equal(before.cloud_queue.waiting[0].id,j.id);assert.equal(before.cloud_queue.waiting[0].reason,'queue_paused');assert.equal(f.station.ledger.get(j.id),undefined);assert.equal(fs.existsSync(f.station.ledger.asset(j.id)),false);assert.equal((await f.ui('/api/status',undefined,'bad')).status,401);
 assert.equal((await f.ui('/api/queue-mode',{mode:'rehearsal'})).status,200);assert.equal(f.station.config.simulation,true);await f.station.sync();await f.station.spool();await f.station.sync();assert.equal(f.station.ledger.get(j.id).attention,'pdf_generated_no_paper');assert.equal(f.station.ledger.count(),1);assert.deepEqual((await f.ui('/api/status')).body.cloud_queue.waiting,[]);
});
t('safe resume refuses existing non-test cloud job, and network save preserves all profiles and identity',async f=>{
 await f.ui('/api/queue-mode',{mode:'pause'});const saved=await f.ui('/api/profiles/manager',{action:'save',kind:'pdf',label:'4x6',width_hundredths:400,height_hundredths:600});assert.equal(saved.status,200);await f.station.sync();const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b);await f.cloud.uploadPrint(j,b,f.dev);await f.station.sync();assert.equal((await f.ui('/api/queue-mode',{mode:'rehearsal'})).body.error,'resolve_non_test_jobs_first');assert.equal(f.station.config.paused,true);const old=JSON.stringify(f.station.config.profiles),id=f.station.config.station_id;assert.equal((await f.ui('/api/network',{endpoint:'https://192.168.10.21:54173'})).status,200);assert.equal(JSON.stringify(f.station.config.profiles),old);assert.equal(f.station.config.station_id,id);assert.equal((await f.ui('/api/network',{endpoint:'https://192.168.evil.invalid:54173'})).status,400);assert.equal(f.station.ledger.count(),0);
},{legacy:true});

// Queue Resume R1: exercise real station HTTP endpoints while a cloud call is in flight.
const deferred=()=>{let resolve;const promise=new Promise(r=>{resolve=r;});return {promise,resolve};};
async function waitFor(check){const deadline=Date.now()+5000;while(!await check()){if(Date.now()>deadline)throw Error('test wait timed out');await new Promise(r=>setTimeout(r,20));}}
async function prepareRehearsal(f){await f.ui('/api/queue-mode',{mode:'pause'});const p=await f.ui('/api/profiles/manager',{action:'save',kind:'pdf',label:'4x6',width_hundredths:400,height_hundredths:600});assert.equal(p.status,200);await f.station.sync();return f.station.config.profiles.find(x=>x.id===p.body.profile_id);}
t('Queue Resume R1 reserves sync slot during authoritative cloud checks and executes the original PDF job',async f=>{
 const p=await prepareRehearsal(f),b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b,{profile_id:p.id,profile_revision:p.revision});await f.cloud.uploadPrint(j,b,f.dev);
 const real=global.fetch,entered=deferred(),release=deferred(),secondRelease=deferred();let configCalls=0,request,concurrent;
 global.fetch=async (url,opt)=>{if(String(url)===f.cloud.base+'/v1/station/config'){configCalls++;if(configCalls===1){entered.resolve();await release.promise;}else await secondRelease.promise;}return real(url,opt);};
 try{request=f.ui('/api/queue-mode',{mode:'rehearsal'});await entered.promise;concurrent=f.station.sync();await new Promise(r=>setTimeout(r,50));assert.equal(configCalls,1,'new auto sync must not enter reserved slot');const status=(await f.ui('/api/status')).body;assert.equal(status.queue_mode_busy,true);assert.equal(status.queue_mode_phase,'checking_cloud');assert.equal((await f.ui('/api/queue-mode',{mode:'rehearsal'})).body.error,'queue_mode_in_progress');release.resolve();const result=await request;assert.equal(result.status,200,JSON.stringify(result));assert.equal(f.station.config.paused,false);assert.equal(f.station.config.simulation,true);await concurrent;}
 finally{release.resolve();secondRelease.resolve();await Promise.allSettled([request,concurrent]);global.fetch=real;}
 await f.station.sync();await f.station.spool();await f.station.sync();assert.equal(f.station.ledger.get(j.id).attention,'pdf_generated_no_paper');assert.equal(f.station.ledger.count(),1);assert.equal((await f.cloud.call('/v1/device/print-jobs/'+j.id,undefined,f.dev.token)).body.state,'simulated');
 const d=(await f.ui('/api/diagnostics')).body;assert.ok(d.events.some(x=>x.code==='resumed'));assert.equal(d.local_job_counts.simulated,1);assert.equal(d.activity.queue_mode_busy,false);assert.equal((await f.ui('/api/diagnostics',undefined,'bad')).status,401);const raw=JSON.stringify(d);for(const secret of [f.st.token,f.station.uiSecret,f.st.id,f.dev.id,f.cloud.base,j.id,f.root])assert.ok(!raw.includes(secret),'diagnostics must exclude private identifiers and paths');
});
t('Queue Resume R1 drains an existing sync, then validates without starting another sync',async f=>{
 await prepareRehearsal(f);const real=global.fetch,entered=deferred(),release=deferred();let calls=0,old,request;
 global.fetch=async (url,opt)=>{if(String(url)===f.cloud.base+'/v1/station/config'&&++calls===1){entered.resolve();await release.promise;}return real(url,opt);};
 try{old=f.station.sync();await entered.promise;request=f.ui('/api/queue-mode',{mode:'rehearsal'});await waitFor(async()=>{const s=(await f.ui('/api/status')).body;return s.queue_mode_busy&&s.queue_mode_phase==='waiting_for_activity';});await f.station.sync();assert.equal(calls,1);release.resolve();await old;const r=await request;assert.equal(r.status,200,JSON.stringify(r));assert.equal(calls,2);assert.equal(f.station.config.simulation,true);assert.equal(f.station.config.paused,false);assert.ok((await f.ui('/api/diagnostics')).body.events.some(x=>x.code==='waiting_for_activity'));}
 finally{release.resolve();await Promise.allSettled([old,request]);global.fetch=real;}
});
t('Queue Resume R1 explicit pause invalidates pending resume and preserves configuration',async f=>{
 await prepareRehearsal(f);const real=global.fetch,entered=deferred(),release=deferred();let request;
 global.fetch=async (url,opt)=>{if(String(url)===f.cloud.base+'/v1/station/jobs'){entered.resolve();await release.promise;}return real(url,opt);};
 try{request=f.ui('/api/queue-mode',{mode:'rehearsal'});await entered.promise;assert.equal((await f.ui('/api/network',{endpoint:'https://192.168.10.21:54173'})).body.error,'queue_mode_in_progress');assert.equal((await f.ui('/api/queue-mode',{mode:'pause'})).status,200);release.resolve();const r=await request;assert.equal(r.body.error,'queue_configuration_changed');assert.equal(f.station.config.paused,true);assert.equal(f.station.config.simulation,true);assert.equal(f.station.ledger.count(),0);}
 finally{release.resolve();await Promise.allSettled([request]);global.fetch=real;}
 assert.equal((await f.ui('/api/queue-mode',{mode:'rehearsal'})).status,200,'reservation released after failure');
});
test('Queue Resume R1 bounded wait leaves queue paused and allows retry',async()=>{
 const f=await setup({queueResumeWaitMs:100});let real=global.fetch,entered=deferred(),release=deferred(),old;
 try{await prepareRehearsal(f);global.fetch=async (url,opt)=>{if(String(url)===f.cloud.base+'/v1/station/config'){entered.resolve();await release.promise;}return real(url,opt);};old=f.station.sync();await entered.promise;const r=await f.ui('/api/queue-mode',{mode:'rehearsal'});assert.equal(r.body.error,'queue_resume_wait_timeout');assert.equal(f.station.config.paused,true);const d=(await f.ui('/api/diagnostics')).body;assert.equal(d.activity.queue_mode_busy,false);assert.ok(d.events.some(x=>x.code==='queue_resume_wait_timeout'));release.resolve();await old;global.fetch=real;assert.equal((await f.ui('/api/queue-mode',{mode:'rehearsal'})).status,200);}
 finally{release.resolve();await Promise.allSettled([old]);global.fetch=real;await f.close();}
});

// Audit LD-008/012: new physical jobs never become simulations; local go-live reviews the real backlog.
test('H5.13.3 holds later physical LAN and cloud requests and enables them only after guarded review',async()=>{
 let calls=[];const f=await setup({legacy:true,print:async d=>calls.push(d.id)});try{
 const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b),lan=f.cloud.job(f.st,f.dev,b);
 await f.cloud.uploadPrint(j,b,f.dev);await f.upload(lan,b);await f.station.sync();await f.station.spool();
 assert.equal(f.station.ledger.get(j.id),undefined);assert.equal(f.station.ledger.get(lan.id).state,'ready');assert.equal((await f.local('/v1/print/jobs/'+lan.id)).body.held_by_safe_test_mode,true);assert.equal(calls.length,0);
 assert.equal((await f.cloud.call('/v1/device/print-jobs/'+j.id,undefined,f.dev.token)).body.state,'ready');
 const s=f.station.config;assert.equal((await f.ui('/api/settings',{endpoint:s.endpoint,profiles:s.profiles,paused:false,simulation:false})).body.error,'use_guarded_queue_mode');
 await f.ui('/api/queue-mode',{mode:'pause'});await f.station.sync();const plan=(await f.ui('/api/physical-review')).body;assert.ok(plan.complete);assert.ok(plan.jobs.some(x=>x.id===j.id));assert.ok(plan.jobs.some(x=>x.id===lan.id));
 assert.equal((await f.ui('/api/queue-mode',{mode:'physical',review_hash:plan.review_hash,confirmation:'wrong'})).body.error,'physical_confirmation_required');
 assert.equal((await f.ui('/api/queue-mode',{mode:'physical',review_hash:'bad',confirmation:'ENABLE PHYSICAL PRINTING'})).body.error,'physical_queue_changed_review_again');
 assert.equal((await f.ui('/api/queue-mode',{mode:'physical',review_hash:plan.review_hash,confirmation:'ENABLE PHYSICAL PRINTING'})).status,200);
 await f.station.sync();await f.station.spool();await f.station.spool();await f.station.sync();await f.station.spool();assert.deepEqual(calls.sort(),[j.id,lan.id].sort());
 assert.equal(f.station.ledger.get(j.id).state,'submitted_unconfirmed');assert.equal(f.station.ledger.get(lan.id).state,'submitted_unconfirmed');
 await f.ui('/api/queue-mode',{mode:'pause'});const again=(await f.ui('/api/physical-review')).body;assert.ok(again.uncertain.length>=2);assert.equal((await f.ui('/api/queue-mode',{mode:'physical',review_hash:again.review_hash,confirmation:'ENABLE PHYSICAL PRINTING'})).status,409);
 }finally{await f.close();}
});
test('H5.13.3 physical hold does not prevent a later explicit PDF request',async()=>{const f=await setup({legacy:true});try{
 await f.ui('/api/queue-mode',{mode:'pause'});const r=await f.ui('/api/profiles/manager',{action:'save',kind:'pdf',label:'4x6',width_hundredths:400,height_hundredths:600});assert.equal(r.status,200);const p=f.station.config.profiles.find(x=>x.id===r.body.profile_id);await f.station.sync();await f.ui('/api/queue-mode',{mode:'rehearsal'});
 const b=await f.cloud.jpeg(),physical=f.cloud.job(f.st,f.dev,b);await f.upload(physical,b);
 for(let i=0;i<21;i++)await f.cloud.uploadPrint(f.cloud.job(f.st,f.dev,b),b,f.dev);
 const pdf=f.cloud.job(f.st,f.dev,b,{profile_id:p.id,profile_revision:p.revision});await f.cloud.uploadPrint(pdf,b,f.dev);await f.station.sync();await f.station.spool();assert.equal(f.station.ledger.get(physical.id).state,'ready');assert.equal(f.station.ledger.get(pdf.id).attention,'pdf_generated_no_paper');
 }finally{await f.close();}});

const controlPath=f=>'/v1/events/'+f.cloud.event.id+'/queue-control';
t('RC2 cancel cloud-only before transfer; durable tombstone suppresses LAN replay',async f=>{
 const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b);await f.cloud.uploadPrint(j,b,f.dev);
 const cmd=(await f.cloud.call(controlPath(f),{kind:'cancel',station_id:f.st.id,job_id:j.id})).body;assert.equal(cmd.state,'pending');
 assert.equal((await f.cloud.call('/v1/device/print-jobs/'+j.id,undefined,f.dev.token)).body.state,'ready');
 assert.equal((await f.cloud.call('/v1/station/jobs',undefined,f.st.token)).body.jobs.length,0);
 await f.station.sync();assert.equal(f.station.ledger.get(j.id).state,'cancelled');assert.equal((await f.cloud.call(controlPath(f))).body.commands[0].state,'acknowledged');
 await f.restart();assert.equal((await f.local('/v1/print/jobs',j)).body.state,'cancelled');await f.station.spool();assert.equal(f.station.ledger.count(),1);
});
t('RC2 pause waits for acknowledgement, holds across station restart; release never resumes',async f=>{
 const route=controlPath(f);assert.equal((await f.cloud.call(route,{kind:'pause',station_id:f.st.id})).body.state,'pending');
 await f.station.sync();assert.equal(f.station.config.paused,true);assert.equal((await f.ui('/api/status')).body.remote_hold,true);
 await f.restart();assert.equal((await f.ui('/api/queue-mode',{mode:'rehearsal'})).body.error,'remote_hold_active');
 assert.equal((await f.cloud.call(route,{kind:'release_hold',station_id:f.st.id})).body.state,'pending');await f.station.sync();
 const status=(await f.ui('/api/status')).body;assert.equal(status.remote_hold,false);assert.equal(status.paused,true);assert.equal(status.simulation,true);
});
t('RC2 known LAN job cancellation and idempotent acknowledgement',async f=>{
 const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b);await f.upload(j,b);await f.station.sync();const route=controlPath(f);
 const cmd=(await f.cloud.call(route,{kind:'cancel',station_id:f.st.id,job_id:j.id})).body;await f.station.sync();const r=f.station.ledger.get(j.id);assert.equal(r.state,'cancelled');
 const ack={id:cmd.id,result:'cancelled',revision:r.revision};assert.equal((await f.cloud.call('/v1/station/controls/ack',ack,f.st.token)).body.state,'acknowledged');assert.equal((await f.cloud.call('/v1/device/print-jobs/'+j.id,undefined,f.dev.token)).body.state,'cancelled');
});
t('RC2 offline submission wins; later remote cancel rejected, never reprints',async f=>{
 const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b);await f.upload(j,b);await f.station.sync();const route=controlPath(f);await f.cloud.call(route,{kind:'cancel',station_id:f.st.id,job_id:j.id});
 await f.station.spool();await f.station.sync();assert.equal(f.station.ledger.get(j.id).state,'simulated');const cmd=(await f.cloud.call(route)).body.commands[0];assert.equal(cmd.state,'rejected');assert.equal(cmd.result,'too_late');
});
t('RC2 missing local history holds station and prevents LAN replay even after release',async f=>{
 const b=await f.cloud.jpeg(),j=f.cloud.job(f.st,f.dev,b);await f.upload(j,b);await f.station.sync();assert.equal(f.station.ledger.get(j.id).state,'ready');f.station.ledger.db.prepare('DELETE FROM jobs WHERE id=?').run(j.id); // synthetic missing ledger only
 const route=controlPath(f);await f.cloud.call(route,{kind:'cancel',station_id:f.st.id,job_id:j.id});await f.station.sync();const cmd=(await f.cloud.call(route)).body.commands[0];assert.equal(cmd.result,'local_history_missing');assert.equal((await f.ui('/api/status')).body.remote_hold,true);assert.equal(f.station.config.paused,true);await f.restart();assert.equal((await f.ui('/api/status')).body.remote_hold,true);assert.equal((await f.cloud.call(route,{kind:'release_hold',station_id:f.st.id})).status,201);await f.station.sync();assert.equal((await f.ui('/api/status')).body.remote_hold,false);assert.equal(f.station.config.paused,true);assert.equal((await f.local('/v1/print/jobs',j)).body.error,'remote_job_quarantined');await f.station.spool();assert.equal(f.station.ledger.get(j.id),undefined);
});

// Actual LAN/grant/ledger path with only the hardware submission boundary replaced.
test('RC3 alternating photo, strip, composed and photo requests keep distinct pinned driver settings',async()=>{
 const {fixture:media}=require('./rc3-fixture.cjs'),ids=['cp9550-photo-4x6','cp9550-strip-pair-type1','cp9550-sheet-pair-type2'];
 const profiles=ids.map((id,i)=>{const p=media(id),b=Buffer.from(p.driver_snapshot.devmode_base64,'base64');b[230]=i;p.driver_snapshot.raw_kind=256+i;p.driver_snapshot.devmode_base64=b.toString('base64');p.driver_snapshot.sha256=P.hash(b);return p;});
 const submitted=[],f=await setup({simulation:false,profiles,print:async d=>{submitted.push({id:d.id,profile:d.profile.id,sha:d.profile.driver_snapshot.sha256,copies:d.copies});}});
 try{const bytes=await f.cloud.jpeg(),jobs=[];for(const [i,id] of [ids[0],ids[1],ids[2],ids[0]].entries()){const j={...f.cloud.job(f.st,f.dev,bytes),profile_id:id,profile_revision:1,copies:1};await f.upload(j,bytes);jobs.push(j);await f.station.spool();assert.equal(f.station.ledger.get(j.id).state,'submitted_unconfirmed');}
 assert.deepEqual(submitted.map(x=>x.profile),jobs.map(x=>x.profile_id));assert.deepEqual(submitted.map(x=>x.sha),jobs.map(j=>profiles.find(p=>p.id===j.profile_id).driver_snapshot.sha256));
 await f.station.spool();assert.equal(submitted.length,4);assert.equal(f.station.ledger.count(),4);
 }finally{await f.close();}
});
