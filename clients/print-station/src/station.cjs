'use strict';
const http=require('node:http'),https=require('node:https'),fs=require('node:fs'),fsp=require('node:fs/promises'),path=require('node:path'),crypto=require('node:crypto');
const {spawn,execFileSync,execFile}=require('node:child_process');const execAsync=require('node:util').promisify(execFile);const Profiles=require('./printer-profiles.cjs');const {Ledger}=require('./ledger.cjs'),P=require('./print-protocol.cjs');
async function jsonBody(req,limit=65536){P.check((req.headers['content-type']||'').split(';')[0]==='application/json','json_required',415);let bytes=0,parts=[];for await(const b of req){bytes+=b.length;P.check(bytes<=limit,'request_too_large',413);parts.push(b);}let x;try{x=JSON.parse(Buffer.concat(parts));}catch{throw new P.ProtocolError('invalid_json');}P.check(x&&typeof x==='object'&&!Array.isArray(x),'json_object_required');return x;}
function send(res,status,obj){res.writeHead(status,{'Content-Type':'application/json','Cache-Control':'no-store','X-Content-Type-Options':'nosniff'});res.end(JSON.stringify(obj));}
async function hashFile(f){const h=crypto.createHash('sha256');for await(const b of fs.createReadStream(f))h.update(b);return h.digest('hex');}
function saveFile(file,obj){const tmp=file+'.new';fs.writeFileSync(tmp,JSON.stringify(obj,null,2),{mode:0o600});const fd=fs.openSync(tmp,'r');fs.fsyncSync(fd);fs.closeSync(fd);fs.renameSync(tmp,file);if(process.platform!=='win32'){const d=fs.openSync(path.dirname(file),'r');fs.fsyncSync(d);fs.closeSync(d);}}
async function cloudCall(cfg,route,body,credential){P.check(cfg.cloud&&cfg.cloud.startsWith('https://')||cfg.testLoopback&&/^http:\/\/127\.0\.0\.1:\d+$/.test(cfg.cloud),'cloud_https_required');const r=await fetch(cfg.cloud+route,{method:body===undefined?'GET':'POST',redirect:'error',signal:AbortSignal.timeout(20000),headers:{Authorization:'Bearer '+(credential===undefined?cfg.token:credential),'Content-Type':'application/json'},body:body===undefined?undefined:JSON.stringify(body)});const data=await r.text();P.check(Buffer.byteLength(data)<2*1024*1024,'cloud_response_too_large',502);let j;try{j=JSON.parse(data);}catch{throw new P.ProtocolError('invalid_cloud_response',502);}if(!r.ok)throw new P.ProtocolError(j.error||'cloud_error',r.status);return j;}
function createStation(options){
 const root=options.root,ledger=new Ledger(root),settingsFile=path.join(root,'settings.json');
 let cfg=options.config|| (fs.existsSync(settingsFile)?JSON.parse(fs.readFileSync(settingsFile)):{});
 cfg={paused:true,simulation:true,profiles:[],cloudRevision:1,...cfg};
 if(!options.config&&!cfg.simulation)cfg.paused=true; // after restart physical go-live requires fresh local review
 cfg.profileRevisions=Object.assign(Object.create(null),cfg.profileRevisions||{});
 for(const p of cfg.profiles)cfg.profileRevisions[p.id]=Math.max(cfg.profileRevisions[p.id]||0,p.revision);
 for(const r of ledger.all('SELECT profile FROM jobs')){const p=JSON.parse(r.profile);cfg.profileRevisions[p.id]=Math.max(cfg.profileRevisions[p.id]||0,p.revision);}
 const native=options.native||path.join(__dirname,'..','LensDropStation.exe');
<<<<<<< Updated upstream
 const uiSecret=crypto.randomBytes(32).toString('hex'),locks=new Set();let active=0,spooling=false,syncing=false,lastCloud='Not connected',closed=false,revoked=false;
 function unprotect(value){return execFileSync(native,['--unprotect'],{input:value,encoding:'utf8',timeout:5000}).trim();}
 if(cfg.protected_token){try{cfg.token=unprotect(cfg.protected_token);}catch{lastCloud='Credential unlock failed; same Windows user required';}}
 if(cfg.protected_pairing){try{cfg.pending=JSON.parse(unprotect(cfg.protected_pairing));}catch{lastCloud='Pairing unlock failed';}}
 function persist(){let out={...cfg};delete out.token;delete out.pending;delete out.testLoopback;
 if(options.save){options.save(out);return;}
 if(cfg.token)out.protected_token=execFileSync(native,['--protect'],{input:cfg.token,encoding:'utf8',timeout:5000}).trim();
 if(cfg.pending)out.protected_pairing=execFileSync(native,['--protect'],{input:JSON.stringify(cfg.pending),encoding:'utf8',timeout:5000}).trim();else delete out.protected_pairing;
 saveFile(settingsFile,out);
=======
 const uiSecret=crypto.randomBytes(32).toString('hex'),locks=new Set();let active=0,spooling=false,syncing=false,lastCloud='Not connected',closed=false,revoked=cfg.cloud_revoked===true;
 let pairingBusy=false,pairingUnlockFailed=false,queueModeBusy=false,queueModePhase='idle';
 const diagnosticEvents=ledger.diagnostics();
 const diagnosticCodes=new Set(['started','waiting_for_activity','checking_cloud','resumed','paused','wait_for_station_activity','queue_resume_wait_timeout','queue_mode_in_progress','queue_configuration_changed','queue_already_running','station_setup_incomplete','station_pairing_busy','enable_simulation_safety_first','configure_test_profile_first','resolve_pending_prints_before_rehearsal','resolve_non_test_jobs_first','review_cloud_queue_before_rehearsal','cloud_identity_changed','cloud_signing_identity_changed','station_token_invalid_or_revoked','cloud_request_timeout','cloud_tls_verification_failed','cloud_dns_failed','cloud_connection_failed','invalid_cloud_response','cloud_response_too_large','station_settings_access_denied','station_settings_disk_full','station_settings_write_failed','station_credential_helper_timeout','station_credential_helper_failed','station_native_helper_missing','station_native_helper_access_denied','station_credential_helper_empty_or_invalid']);
 function noteDiagnostic(operation,code){const e={at:Date.now(),operation:['queue_mode','cloud_sync'].includes(operation)?operation:'other',code:diagnosticCodes.has(code)?code:'other_error'};diagnosticEvents.push(e);if(diagnosticEvents.length>80)diagnosticEvents.shift();try{ledger.diagnostic(e.operation,e.code,e.at);}catch{/* Diagnostics cannot disrupt receipt or print safety. */}}
 let cloudQueue={station_id:null,checked_at:0,waiting:[],error:null},published={station_id:null,checked_at:0,profiles:[]};
 function scopedQueue(){return cloudQueue.station_id===cfg.station_id&&!revoked?cloudQueue:{checked_at:0,waiting:[],error:null};}
 function waitingJobs(list){return list.jobs.filter(j=>j.station_id===cfg.station_id&&j.event_id===cfg.event_id&&!ledger.get(j.id)).map(j=>{const p=cfg.profiles.find(p=>p.id===j.profile_id&&p.revision===j.profile_revision),perm=cfg.permissions?.find(x=>x.id===j.device_id);return {id:j.id,profile_id:j.profile_id,profile_revision:j.profile_revision,copies:j.copies,state:j.state,reason:!p?'profile_changed_reselect':!perm?.print||perm.station_id!==cfg.station_id||j.copies>perm.max_copies?'printing_not_authorized':cfg.paused?'queue_paused':cfg.simulation&&!['pdf','simulation'].includes(Profiles.mode(p))?'held_by_safe_test_mode':'waiting_for_download'};});}
 function localAddresses(){return Object.values(require('node:os').networkInterfaces()).flat().filter(x=>x&&!x.internal&&x.family==='IPv4'&&/^(10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)/.test(x.address)).map(x=>x.address).filter((x,i,a)=>a.indexOf(x)===i);}
 function privateEndpoint(value){let u;try{u=new URL(value);}catch{throw new P.ProtocolError('private_ipv4_port_54173_required');}P.check(u.protocol==='https:'&&require('node:net').isIP(u.hostname)===4&&/^(10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)/.test(u.hostname)&&!u.username&&!u.password&&!u.search&&!u.hash&&u.pathname==='/'&&u.port==='54173','private_ipv4_port_54173_required');return u.origin;}
 function secretTransform(mode,value){
  let result;try{result=execFileSync(native,[mode],{input:value,encoding:'utf8',timeout:20000,windowsHide:true,stdio:['pipe','pipe','pipe']}).trim();}catch(e){
   const code=e.code==='ENOENT'?'station_native_helper_missing':e.code==='ETIMEDOUT'?'station_credential_helper_timeout':e.code==='EACCES'||e.code==='EPERM'?'station_native_helper_access_denied':'station_credential_helper_failed';
   throw new P.ProtocolError(code,503);
  }
  P.check(result&&(mode!=='--protect'||/^[A-Za-z0-9+/]+={0,2}$/.test(result)),'station_credential_helper_empty_or_invalid',503);
  return result;
 }
 function unprotect(value){return secretTransform('--unprotect',value);}
 const protectedValues=require('./credential-cache.cjs').create((value)=>secretTransform('--protect',value));
 if(cfg.protected_token){try{cfg.token=unprotect(cfg.protected_token);protectedValues.seed('token',cfg.token,cfg.protected_token);}catch{lastCloud='Credential unlock failed; same Windows user required';}}
 if(cfg.protected_pairing){try{cfg.pending=JSON.parse(unprotect(cfg.protected_pairing));P.check(cfg.pending&&P.UUID.test(cfg.pending.id)&&P.SHA.test(cfg.pending.secret)&&P.SHA.test(cfg.pending.claim_secret)&&P.SHA.test(cfg.pending.credential)&&P.UUID.test(cfg.pending.client_id),'station_pairing_state_invalid');protectedValues.seed('pairing',JSON.stringify(cfg.pending),cfg.protected_pairing);}catch{delete cfg.pending;pairingUnlockFailed=true;lastCloud='Pairing unlock failed; same Windows user required';}}
 function persist(next=cfg){let out={...next};delete out.token;delete out.pending;delete out.testLoopback;
 if(options.save){options.save(out);return;}
 if(next.token)out.protected_token=protectedValues.get('token',next.token);else if(!next.station_id)delete out.protected_token;
 if(next.pending)out.protected_pairing=protectedValues.get('pairing',JSON.stringify(next.pending));else if(!pairingUnlockFailed)delete out.protected_pairing;
 try{saveFile(settingsFile,out);protectedValues.commit('token',next.token,out.protected_token);protectedValues.commit('pairing',next.pending?JSON.stringify(next.pending):null,out.protected_pairing);}catch(e){
 // Log only allowlisted OS operation/error identifiers, never paths or credentials.
 const op=['open','write','fsync','close','rename','fdatasync'].includes(e.syscall)?e.syscall:'other';
 const code=/^[A-Z][A-Z0-9_]{1,30}$/.test(String(e.code))?e.code:'UNKNOWN';
 console.error('Station settings write: '+op+' '+code);
 throw new P.ProtocolError(e.code==='ENOSPC'?'station_settings_disk_full':e.code==='EACCES'||e.code==='EPERM'||e.code==='EBUSY'?'station_settings_access_denied':'station_settings_write_failed',503);
>>>>>>> Stashed changes
 }
 const pem=options.cert||fs.readFileSync(path.join(root,'station-cert.pem')),key=options.key||fs.readFileSync(path.join(root,'station-key.pem'));const cert=new crypto.X509Certificate(pem);const certHash=P.hash(cert.raw);
<<<<<<< Updated upstream
=======
 function saveSettings(next){persist(next);cfg=next;}
 async function installedPrinters(){if(options.printers)return options.printers();P.check(process.platform==='win32','windows_printers_only',409);const r=await execAsync(native,['--printers'],{encoding:'utf8',timeout:15000,maxBuffer:1048576,windowsHide:true});return JSON.parse(r.stdout);}
 function nextProfiles(profiles){const rev=Object.assign(Object.create(null),cfg.profileRevisions);for(const p of profiles)rev[p.id]=Math.max(rev[p.id]||0,p.revision);return {...cfg,profiles,profileRevisions:rev};}
 function sameScope(j){return !!cfg.station_id&&j.station_id===cfg.station_id&&j.event_id===cfg.event_id;}
 function activeRows(sql,...args){return ledger.all(sql,...args).filter(r=>sameScope(JSON.parse(r.spec)));}
 function isTestProfile(p){return ['pdf','simulation'].includes(Profiles.mode(p));}
 function isTestJob(j){const p=cfg.profiles.find(x=>x.id===j.profile_id&&x.revision===j.profile_revision);return !!p&&isTestProfile(p);}
 function localPublic(r){const row=ledger.public(r),p=JSON.parse(r.profile);return {...row,held_by_safe_test_mode:cfg.simulation&&['receiving','ready'].includes(r.state)&&!isTestProfile(p),legacy_capture_review:!isTestProfile(p)&&p.simulation&&!p.explicit_mode_v2&&['ready','failed_before_submit'].includes(r.state)};}
>>>>>>> Stashed changes
 function profileFor(j){const x=cfg.profiles.find(p=>p.id===j.profile_id&&p.revision===j.profile_revision);P.check(x,'profile_changed_reselect',409);return x;}
 function authorized(req,job){P.check(cfg.station_id&&cfg.public_key&&!revoked,'station_not_paired',503);const grant=P.verify(req.headers['x-lensdrop-grant'],cfg.public_key);const secret=/^Bearer (.+)$/.exec(req.headers.authorization||'')?.[1]||'';P.check(P.SHA.test(secret)&&P.hash(secret)===grant.auth_hash,'lan_auth_required',401);P.check(grant.station_id===cfg.station_id&&grant.event_id===cfg.event_id,'station_scope_mismatch',403);P.check(!(cfg.revoked_devices||[]).includes(grant.device_id),'device_revoked',403);if(cfg.permissions){const perm=cfg.permissions.find(d=>d.id===grant.device_id);P.check(perm?.print&&perm.station_id===cfg.station_id,'printing_not_authorized',403);P.check(!job||job.copies<=perm.max_copies,'copies_not_permitted',403);}
 if(job){P.allowed(job,grant);profileFor(job);}return grant;}
 async function lock(id,fn){P.check(!locks.has(id),'print_job_busy',409);P.check(active<4,'station_busy',429);locks.add(id);active++;try{return await fn();}finally{locks.delete(id);active--;}}
 async function receive(req,url,row,res){return lock(row.id,async()=>{row=ledger.get(row.id);P.check(row.state==='receiving','print_asset_closed',409);const j=JSON.parse(row.spec),offset=Number(url.searchParams.get('offset')),length=Number(req.headers['content-length']);P.check(Number.isSafeInteger(offset)&&offset===row.offset,'print_offset_mismatch',409);P.check((req.headers['content-type']||'').split(';')[0]==='application/octet-stream','binary_required',415);P.check(Number.isInteger(length)&&length>0&&length<=P.CHUNK&&offset+length<=j.bytes,'invalid_chunk_size',413);const stat=fs.statfsSync(root);P.check(stat.bavail*stat.bsize>length+(options.freeReserve??256*1024**2),'station_storage_low',507);let n=0,parts=[];for await(const b of req){n+=b.length;P.check(n<=length,'invalid_chunk_size',413);parts.push(b);}const data=Buffer.concat(parts);P.check(n===length&&P.hash(data)===req.headers['x-chunk-sha256'],'chunk_checksum_mismatch',422);const file=ledger.asset(row.id);let fh;try{fh=await fsp.open(file,fs.existsSync(file)?'r+':'w',0o600);P.check((await fh.stat()).size>=offset,'station_asset_lost',409);await fh.truncate(offset);await fh.write(data,0,data.length,offset);await fh.sync();}finally{await fh?.close();}send(res,200,ledger.public(ledger.offset(row.id,offset+length)));});}
 async function finish(row){const j=JSON.parse(row.spec);P.check(row.offset===j.bytes,'print_image_incomplete',409);P.check(await hashFile(ledger.asset(row.id))===j.sha256,'print_image_checksum_mismatch',422);const fd=fs.openSync(ledger.asset(row.id),'r'),header=Buffer.alloc(3);fs.readSync(fd,header,0,3,0);fs.closeSync(fd);P.check(header.equals(Buffer.from([255,216,255])),'print_jpeg_required',422);return ledger.state(row.id,'ready');}
 async function localRoute(req,res){res.setHeader('Cache-Control','no-store');const u=new URL(req.url,'https://station'),p=u.pathname;let m;
 if(p==='/v1/info'&&req.method==='GET'){authorized(req);return send(res,200,{station_id:cfg.station_id,event_id:cfg.event_id,label:cfg.label,paused:cfg.paused,simulation:cfg.simulation,profiles:P.profiles(cfg.profiles)});}
 if(p==='/v1/print/jobs'&&req.method==='POST'){const j=P.job(await jsonBody(req)),g=authorized(req,j);return send(res,201,localPublic(ledger.put(j,{...profileFor(j),simulation:isTestJob(j),explicit_mode_v2:true},g.exp)));}
 if((m=/^\/v1\/print\/jobs\/([0-9a-f-]+)(\/(chunks|complete))?$/.exec(p))){const row=ledger.get(m[1]);P.check(row,'print_job_not_found',404);const j=JSON.parse(row.spec),g=authorized(req);P.check(g.device_id===j.device_id&&g.event_id===j.event_id&&g.station_id===j.station_id,'print_scope_mismatch',403);
 if(!m[2]&&req.method==='GET'){if(g.exp>row.expires&&g.profiles.some(p=>p.id===j.profile_id&&p.revision===j.profile_revision)&&j.copies<=g.max_copies)ledger.db.prepare('UPDATE jobs SET expires=? WHERE id=?').run(g.exp,row.id);return send(res,200,localPublic(row));}
 if(m[3]==='chunks'&&req.method==='POST'){P.allowed(j,g);return receive(req,u,row,res);}
 if(m[3]==='complete'&&req.method==='POST'){P.allowed(j,g);await jsonBody(req);return lock(row.id,async()=>{const r=ledger.get(row.id);return send(res,200,localPublic(r.state==='receiving'?await finish(r):r));});}}
 throw new P.ProtocolError('not_found',404);
 }
 const handle=fn=>(req,res)=>fn(req,res).catch(e=>{if(res.headersSent){res.destroy();return;}send(res,e.status||500,{error:e instanceof P.ProtocolError?e.code:'station_error'});});
 const lan=https.createServer({key,cert:pem,minVersion:'TLSv1.2'},handle(localRoute));lan.requestTimeout=60000;lan.headersTimeout=10000;
 const publicDir=path.join(__dirname,'..','public');
 async function uiRoute(req,res){const u=new URL(req.url,'http://localhost');const p=u.pathname;
 res.setHeader('Content-Security-Policy',"default-src 'self'; script-src 'self'; img-src 'self' blob:; style-src 'self'; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'");res.setHeader('X-Frame-Options','DENY');res.setHeader('Referrer-Policy','no-referrer');res.setHeader('X-Content-Type-Options','nosniff');
 if(req.method==='GET'&&['/','/app.js','/style.css','/qr.js','/staff-desk.js','/staff-desk.css','/operations-shell.js'].includes(p)){const file=p==='/'?'index.html':p.slice(1);res.writeHead(200,{'Content-Type':file.endsWith('.js')?'text/javascript':file.endsWith('.css')?'text/css':'text/html','Cache-Control':'no-store'});return res.end(fs.readFileSync(path.join(publicDir,file)));}
 P.check(req.headers['x-station-ui']===uiSecret,'local_ui_auth_required',401);
 // The rehearsal transition owns the sync/spool slot. Explicit pause remains available.
 if(queueModeBusy&&req.method==='POST'&&['/api/settings','/api/network','/api/profiles/manager','/api/pair','/api/pair/retry','/api/pair/check'].includes(p))throw new P.ProtocolError('queue_mode_in_progress',409);
 if(p==='/api/diagnostics'&&req.method==='GET'){
  const counts=Object.fromEntries(ledger.all('SELECT state,count(*) n FROM jobs GROUP BY state').map(r=>[r.state,r.n]));
  const waiting={};for(const j of scopedQueue().waiting)waiting[j.reason]=(waiting[j.reason]||0)+1;
  return send(res,200,{schema:'lensdrop.station.diagnostics/1',version:'H6 Station',generated_at:Date.now(),paused:!!cfg.paused,simulation:!!cfg.simulation,paired:!!cfg.station_id,revoked,activity:{syncing,spooling,active_transfers:active,pairing:pairingBusy,queue_mode_busy:queueModeBusy,queue_mode_phase:queueModePhase},cloud_seen:cfg.cloud_seen||0,cloud_queue_checked_at:scopedQueue().checked_at,cloud_waiting_counts:waiting,local_job_counts:counts,profile_counts:{pdf:cfg.profiles.filter(p=>Profiles.mode(p)==='pdf').length,simulation:cfg.profiles.filter(p=>Profiles.mode(p)==='simulation').length,other:cfg.profiles.filter(p=>!['pdf','simulation'].includes(Profiles.mode(p))).length},events:diagnosticEvents.slice(),scope:'Last 80 redacted events retained across restarts. No credentials, identities, filenames, URLs, local paths, or images.'});
 }
 if(/^\/api\/staff\/(?:config|photos|lookup|orders|assign|collect|cancel-prepared|groups(?:\/[0-9a-f-]+\/members)?|photo\/[0-9a-f-]+\/(?:thumb|delivery))$/.test(p)){
  P.check(cfg.token&&!revoked,'station_not_paired',403);
  const remote='/v1/station/staff/'+p.slice('/api/staff/'.length)+u.search;
  if(/\/photo\//.test(p)&&req.method==='GET'){
   const r=await fetch(cfg.cloud+remote,{headers:{Authorization:'Bearer '+cfg.token},redirect:'error',signal:AbortSignal.timeout(20000)});
   if(!r.ok){let err;try{err=await r.json();}catch{}throw new P.ProtocolError(err?.error||'staff_preview_unavailable',r.status);}
   let bytes=0;res.writeHead(200,{'Content-Type':'image/jpeg','Cache-Control':'no-store'});const {Readable,Transform}=require('node:stream');const cap=new Transform({transform(b,enc,done){bytes+=b.length;done(bytes>12*1024*1024?new P.ProtocolError('preview_too_large',413):null,b);}});await require('node:stream/promises').pipeline(Readable.fromWeb(r.body),cap,res);return;
  }
  P.check(['GET','POST'].includes(req.method),'method_not_allowed',405);
  const body=req.method==='POST'?await jsonBody(req):undefined;
  return send(res,200,await cloudCall(cfg,remote,body));
 }
<<<<<<< Updated upstream
 if(p==='/api/status'&&req.method==='GET')return send(res,200,{station_id:cfg.station_id,event_id:cfg.event_id,label:cfg.label,cloud:cfg.cloud,endpoint:cfg.endpoint,certificate_sha256:certHash,paused:cfg.paused,simulation:cfg.simulation,profiles:cfg.profiles,profile_revisions:cfg.profileRevisions,connection:lastCloud,revoked,cloud_seen:cfg.cloud_seen,paired:!!cfg.token,pairing:cfg.pending?{code:cfg.pending.code,kind:cfg.pending.kind}:null,jobs:ledger.all('SELECT * FROM jobs ORDER BY created DESC LIMIT 100').map(r=>ledger.public(r))});
 if(p==='/api/printer-presets'&&req.method==='GET')return send(res,200,{presets:Profiles.PRESETS});
 if(p==='/api/capture-printer'&&req.method==='POST'){const b=await jsonBody(req);P.check(process.platform==='win32','windows_printers_only',409);P.check(typeof b.printer==='string'&&b.printer.length>0&&b.printer.length<=256,'invalid_printer');P.check(cfg.paused&&!spooling,'pause_before_capturing_driver',409);P.check(!ledger.all("SELECT profile FROM jobs WHERE state IN ('receiving','ready','submitting','outcome_unknown','submitted_unconfirmed','failed_before_submit')").some(r=>!JSON.parse(r.profile).driver_snapshot),'resolve_legacy_jobs_before_driver_change',409);const out=await execAsync(native,['--capture-settings',b.printer],{encoding:'utf8',timeout:30000,maxBuffer:262144,windowsHide:true});const capture=JSON.parse(out.stdout);return send(res,200,Profiles.snapshot(capture,b.printer));}
 if(p==='/api/phone-invite'&&req.method==='POST'){const b=await jsonBody(req);return send(res,201,await cloudCall(cfg,'/v1/station/phone-invite',{origin:cfg.cloud,label:b.label}));}
 if(p==='/api/printers'&&req.method==='GET'){P.check(process.platform==='win32','windows_printers_only',409);let value=JSON.parse(execFileSync(native,['--printers'],{encoding:'utf8',timeout:15000}));return send(res,200,value);}
 if(p==='/api/pair'&&req.method==='POST'){const b=await jsonBody(req);P.check(!ledger.all("SELECT id FROM jobs WHERE state IN ('receiving','ready','submitting','outcome_unknown','submitted_unconfirmed') LIMIT 1").length,'resolve_pending_prints_before_pairing',409);P.check(!cfg.station_id,'station_already_paired',409);const u=new URL(b.url),parts=u.hash.slice(1).split('.');P.check(u.protocol==='https:'&&u.pathname==='/pair'&&!u.username&&!u.password&&P.UUID.test(parts[0])&&P.SHA.test(parts[1]),'invalid_staff_invitation');
 const credential=crypto.randomBytes(32).toString('hex'),secret=crypto.randomBytes(32).toString('hex');cfg.cloud=u.origin;cfg.pending={id:parts[0],secret:parts[1],claim_secret:secret,credential,client_id:crypto.randomUUID()};persist();return claimPending(res);}
 if(p==='/api/pair/retry'&&req.method==='POST'){await jsonBody(req);P.check(cfg.pending,'no_pending_pairing',409);return claimPending(res);}
 if(p==='/api/pair/check'&&req.method==='POST'){await jsonBody(req);P.check(cfg.pending,'no_pending_pairing',409);const a=await cloudCall(cfg,'/v1/pairings/'+cfg.pending.id+'/status',undefined,cfg.pending.claim_secret);P.check(a.kind==='station','phone_invitation_not_station',409);if(a.state==='approved'){cfg.token=cfg.pending.credential;cfg.station_id=a.entity_id;cfg.event_id=a.event.id;cfg.label=a.label;cfg.public_key=a.print_public_key;delete cfg.pending;persist();}return send(res,200,a);}
 if(p==='/api/settings'&&req.method==='POST'){const b=await jsonBody(req,1048576);P.check(typeof b.paused==='boolean'&&typeof b.simulation==='boolean','invalid_settings');const u=new URL(b.endpoint);P.check(u.protocol==='https:'&&require('node:net').isIP(u.hostname)===4&&/^(10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)/.test(u.hostname)&&!u.username&&!u.password&&!u.search&&!u.hash&&u.pathname==='/'&&u.port==='54173','private_ipv4_port_54173_required');P.check(Array.isArray(b.profiles),'invalid_profiles');const safe=Profiles.normalize(b.profiles,cfg.profiles);for(const p of safe)if(!cfg.profiles.some(x=>x.id===p.id))P.check(p.revision>(cfg.profileRevisions[p.id]||0),'retired_profile_revision_must_increase',409);
 if(!b.simulation)P.check(process.platform==='win32'&&fs.existsSync(native),'native_printer_unavailable',409);cfg.endpoint=u.origin;cfg.paused=b.paused;cfg.simulation=b.simulation;cfg.profiles=safe;for(const p of safe)cfg.profileRevisions[p.id]=Math.max(cfg.profileRevisions[p.id]||0,p.revision);persist();return send(res,200,{ok:true});}
 if(p==='/api/job-action'&&req.method==='POST'){const b=await jsonBody(req),r=ledger.get(b.id);P.check(r,'job_not_found',404);if(b.action==='confirm'){P.check(['submitted_unconfirmed','outcome_unknown'].includes(r.state),'job_not_confirmable',409);ledger.state(r.id,'operator_confirmed');}else if(b.action==='cancel'){P.check(['receiving','ready','failed_before_submit','authorization_expired'].includes(r.state),'cannot_cancel_submitted_print',409);ledger.state(r.id,'cancelled');}else if(b.action==='retry'){P.check(['failed_before_submit','authorization_expired'].includes(r.state),'manual_review_required',409);
 const j=JSON.parse(r.spec);P.check(r.expires>Date.now(),'refresh_authorization_before_retry',409);profileFor(j);
=======
 if(p==='/api/status'&&req.method==='GET')return send(res,200,{station_id:cfg.station_id,event_id:cfg.event_id,label:cfg.label,cloud:cfg.cloud,endpoint:cfg.endpoint,certificate_sha256:certHash,paused:cfg.paused,simulation:cfg.simulation,profiles:cfg.profiles,profile_revisions:cfg.profileRevisions,connection:lastCloud,revoked,cloud_seen:cfg.cloud_seen,paired:!!cfg.station_id,can_repair:!!(cfg.station_id&&cfg.token&&revoked&&lastCloud==='station_token_invalid_or_revoked'&&!pairingUnlockFailed),repair_event_id:cfg.repair_event_id||null,pairing:cfg.pending?{code:cfg.pending.code,kind:cfg.pending.kind}:null,pairing_busy:pairingBusy,pairing_unlock_failed:pairingUnlockFailed,queue_mode_busy:queueModeBusy,queue_mode_phase:queueModePhase,cloud_queue:scopedQueue(),published_profiles:published.station_id===cfg.station_id&&!revoked?published.profiles:[],published_checked_at:published.station_id===cfg.station_id&&!revoked?published.checked_at:0,lan_candidates:localAddresses(),jobs:ledger.all('SELECT * FROM jobs ORDER BY created DESC LIMIT 100').map(r=>localPublic(r))});
 if(p==='/api/printer-presets'&&req.method==='GET')return send(res,200,{presets:Profiles.PRESETS});
 if(p==='/api/capture-printer'&&req.method==='POST'){const b=await jsonBody(req);P.check(process.platform==='win32','windows_printers_only',409);P.check(typeof b.printer==='string'&&b.printer.length>0&&b.printer.length<=256,'invalid_printer');P.check(cfg.paused&&!spooling,'pause_before_capturing_driver',409);P.check(!ledger.all("SELECT profile FROM jobs WHERE state IN ('receiving','ready','submitting','outcome_unknown','submitted_unconfirmed','failed_before_submit')").some(r=>!JSON.parse(r.profile).driver_snapshot),'resolve_legacy_jobs_before_driver_change',409);const out=await execAsync(native,['--capture-settings',b.printer],{encoding:'utf8',timeout:30000,maxBuffer:262144,windowsHide:true});const capture=JSON.parse(out.stdout);return send(res,200,Profiles.snapshot(capture,b.printer));}
 if(p==='/api/phone-invite'&&req.method==='POST'){const b=await jsonBody(req);return send(res,201,await cloudCall(cfg,'/v1/station/phone-invite',{origin:cfg.cloud,label:b.label}));}
 if(p==='/api/printers'&&req.method==='GET')return send(res,200,await installedPrinters());
 if(p==='/api/profiles/manager'&&req.method==='POST'){
  const b=await jsonBody(req);P.check(cfg.paused&&!spooling,'pause_before_editing_profiles',409);
  const prior=b.id?cfg.profiles.find(x=>x.id===b.id):null;
  if(b.id)P.check(prior&&Profiles.mode(prior)!=='legacy','managed_profile_not_found',404);
  if(b.action==='remove'){P.check(prior,'managed_profile_not_found',404);saveSettings(nextProfiles(cfg.profiles.filter(x=>x.id!==prior.id)));return send(res,200,{ok:true});}
  P.check(b.action==='save'&&['pdf','simulation','windows'].includes(b.kind),'invalid_profile_type');
  P.check(!prior||Profiles.mode(prior)===b.kind,'profile_type_change_requires_new_profile');
  P.check(typeof b.label==='string'&&b.label.trim().length>0,'invalid_profile_label');
  const kind=b.kind,id=prior?.id||({pdf:'pdf-',simulation:'sim-',windows:'win-'}[kind]+crypto.randomBytes(12).toString('hex'));
  let printer=kind==='pdf'?'LENSDROP_PDF':kind==='simulation'?'LENSDROP_SIMULATION':b.printer;
  const profile={id,revision:(prior?.revision||0)+1,label:Profiles.managerLabel(kind,b.label),fit:'contain',width_hundredths:b.width_hundredths,height_hundredths:b.height_hundredths,printer};
  if(kind==='windows'){
   P.check(typeof printer==='string'&&printer.length>0&&!/pdf|xps|onenote|fax|file writer/i.test(printer),'virtual_queue_use_builtin_pdf');
   P.check(!/cp[\s_-]*9550/i.test(printer),'use_builtin_cp9550_profile');
   const list=await installedPrinters(),q=list.find(x=>x.name===printer);
   P.check(q&&q.papers.some(x=>x.width_hundredths===b.width_hundredths&&x.height_hundredths===b.height_hundredths),'select_installed_printer_paper',409);
   P.check(cfg.paused&&!spooling,'pause_before_editing_profiles',409);
   if(prior)P.check(cfg.profiles.find(x=>x.id===prior.id)?.revision===prior.revision,'profile_changed_reselect',409);
  }
  const safe=Profiles.normalize([...cfg.profiles.filter(x=>x.id!==id),profile],cfg.profiles);saveSettings(nextProfiles(safe));return send(res,200,{ok:true,profile_id:id});
 }
 if(p==='/api/profiles/test'&&req.method==='POST'){
  const b=await jsonBody(req);P.check(cfg.paused&&!spooling,'pause_before_testing_profile',409);const profile=cfg.profiles.find(x=>x.id===b.id);P.check(profile,'profile_not_found',404);const mode=Profiles.mode(profile);P.check(['pdf','simulation'].includes(mode),'physical_test_use_authorized_queue',409);
  if(mode==='simulation')return send(res,200,{state:'simulated',message:'Local simulation: no paper or cloud job.'});
  const id=crypto.randomUUID();try{PDF.writePDF(root,id,fs.readFileSync(path.join(__dirname,'pdf-test.jpg')),profile,1);}catch(e){if(e instanceof P.ProtocolError)throw e;throw new P.ProtocolError('pdf_output_write_failed',503);}return send(res,200,{state:'pdf_generated',id,filename:id+'.pdf'});
 }
 if(req.method==='GET'&&/^\/api\/pdf\/[a-f0-9-]{36}$/.test(p)){
  const file=PDF.outputPath(root,p.split('/').pop());let st;try{st=fs.lstatSync(file);}catch{throw new P.ProtocolError('pdf_not_found',404);}P.check(st.isFile()&&!st.isSymbolicLink()&&st.size<=P.MAX_FILE+65536,'pdf_not_found',404);
  res.writeHead(200,{'Content-Type':'application/pdf','Content-Disposition':'attachment; filename="'+path.basename(file)+'"','Content-Length':st.size,'Cache-Control':'no-store'});const stream=fs.createReadStream(file);stream.on('error',()=>res.destroy());return stream.pipe(res);
 }
 if(p==='/api/pair'&&req.method==='POST'){const b=await jsonBody(req);return pairingAction(async()=>{
 P.check(!ledger.all("SELECT * FROM jobs WHERE state IN ('receiving','ready','submitting','outcome_unknown','submitted_unconfirmed','failed_before_submit','authorization_expired')").some(r=>!cfg.station_id||sameScope(JSON.parse(r.spec))),'resolve_pending_prints_before_pairing',409);
 let u;try{u=new URL(b.url);}catch{throw new P.ProtocolError('invalid_staff_invitation');}const parts=u.hash.slice(1).split('.');P.check(u.protocol==='https:'&&u.pathname==='/pair'&&!u.username&&!u.password&&!u.search&&parts.length===2&&P.UUID.test(parts[0])&&P.SHA.test(parts[1]),'invalid_staff_invitation');
 // Explicit recovery is restricted to the same cloud and old event, and a fresh
 // authoritative credential rejection. Network outages / arbitrary 401s do not qualify.
 if(cfg.station_id){
  P.check(b.replace_revoked===true,'station_already_paired',409);
  P.check(cfg.token&&cfg.cloud===u.origin,'repair_same_cloud_required',409);
  P.check(cfg.paused&&!spooling&&!syncing&&!active,'pause_and_wait_before_repair',409);
  let denied=false;try{await cloudCall(cfg,'/v1/station/config');}catch(e){if(e.status===401&&e.code==='station_token_invalid_or_revoked')denied=true;else throw e;}
  P.check(denied,'station_still_authorized',409);
  P.check(cfg.paused&&!spooling&&!syncing&&!active,'pause_and_wait_before_repair',409);
  revoked=true;lastCloud='station_token_invalid_or_revoked';
 }
 // Same invitation must retain its originally saved claim identity on every retry.
 if(cfg.pending&&cfg.cloud===u.origin&&cfg.pending.id===parts[0]){P.check(cfg.pending.secret===parts[1],'invalid_staff_invitation');return claimPending(res);}
 const pending={id:parts[0],secret:parts[1],claim_secret:crypto.randomBytes(32).toString('hex'),credential:crypto.randomBytes(32).toString('hex'),client_id:crypto.randomUUID()};
 // Never contact cloud until the recovery credentials have been saved successfully.
 if(cfg.station_id){
  const next={...cfg,cloud:u.origin,pending,repair_event_id:cfg.event_id,paused:true,simulation:true,cloudRevision:1};
  for(const k of ['station_id','event_id','label','token','protected_token','protected_pairing','public_key','permissions','revoked_devices','cloud_seen','cloud_revoked','last_sync_attempt'])delete next[k];
  commitPair(next);revoked=false;lastCloud='Replacement invitation pending';
 }else{P.check(!cfg.repair_event_id||cfg.cloud===u.origin,'repair_same_cloud_required',409);commitPair({...cfg,cloud:u.origin,pending});}
 return claimPending(res);});}
 if(p==='/api/pair/retry'&&req.method==='POST'){await jsonBody(req);return pairingAction(async()=>{P.check(!cfg.station_id,'station_already_paired',409);P.check(cfg.pending,'no_pending_pairing',409);return claimPending(res);});}
 if(p==='/api/pair/check'&&req.method==='POST'){await jsonBody(req);return pairingAction(async()=>{P.check(cfg.pending?.kind==='station'&&/^\d{6}$/.test(cfg.pending.code||''),'claim_station_invitation_first',409);const a=await cloudCall(cfg,'/v1/pairings/'+cfg.pending.id+'/status',undefined,cfg.pending.claim_secret);P.check(a.kind==='station','phone_invitation_not_station',409);P.check(!cfg.repair_event_id||a.event?.id===cfg.repair_event_id,'repair_same_event_required',409);if(a.state==='approved'){const next={...cfg,token:cfg.pending.credential,station_id:a.entity_id,event_id:a.event.id,label:a.label,public_key:a.print_public_key};delete next.pending;delete next.repair_event_id;commitPair(next);}return send(res,200,a);});}
 // Independent quick controls never rewrite profile mappings or enable physical paper.
 if(p==='/api/network'&&req.method==='POST'){
  const b=await jsonBody(req);P.check(!pairingBusy&&cfg.paused&&!spooling,'pause_before_network_change',409);
  saveSettings({...cfg,endpoint:privateEndpoint(b.endpoint)});return send(res,200,{ok:true});
 }
 function physicalPlan(list){
  const remote=list.jobs,rows=activeRows("SELECT * FROM jobs WHERE state IN ('receiving','ready','failed_before_submit','authorization_expired','submitting','submitted_unconfirmed','outcome_unknown')").map(r=>({...JSON.parse(r.spec),state:r.state,revision:r.revision,legacy_review:localPublic(r).legacy_capture_review,local:true}));
  const jobs=[...remote.map(j=>({...j,local:false})),...rows].sort((a,b)=>a.id.localeCompare(b.id)||Number(a.local)-Number(b.local));
  const summary=jobs.map(j=>({id:j.id,state:j.state,profile_id:j.profile_id,profile_revision:j.profile_revision,copies:j.copies,local:j.local,legacy_review:!!j.legacy_review,revision:j.revision??j.report_revision??0}));
  return {complete:list.complete,jobs:summary,uncertain:summary.filter(j=>['submitting','submitted_unconfirmed','outcome_unknown'].includes(j.state)),incomplete:summary.filter(j=>['awaiting_file','receiving','failed_before_submit','authorization_expired'].includes(j.state)),conflicts:summary.filter(j=>j.legacy_review||!cfg.profiles.some(x=>x.id===j.profile_id&&x.revision===j.profile_revision)),review_hash:P.hash(JSON.stringify(summary))};
 }
 if(p==='/api/physical-review'&&req.method==='GET'){P.check(cfg.paused&&cfg.station_id&&!revoked&&!queueModeBusy,'pause_before_physical_review',409);const list=await cloudCall(cfg,'/v1/station/queue-review');P.check(list.complete,'review_cloud_queue_before_physical',409);return send(res,200,physicalPlan(list));}
 if(p==='/api/queue-mode'&&req.method==='POST'){
  const b=await jsonBody(req);P.check(!pairingBusy,'station_pairing_busy',409);
  P.check(['pause','rehearsal','physical'].includes(b.mode),'invalid_queue_mode');
  if(b.mode==='pause'){saveSettings({...cfg,paused:true});noteDiagnostic('queue_mode','paused');return send(res,200,{ok:true});}
  P.check(!queueModeBusy,'queue_mode_in_progress',409);
  // Reserve BEFORE awaiting: automatic sync/spool cannot start in the middle of the
  // two authoritative cloud checks. Existing activity drains under the same reservation.
  queueModeBusy=true;queueModePhase='waiting_for_activity';noteDiagnostic('queue_mode','started');
  const scope=cfg.station_id,token=cfg.token,old=cfg;
  const physical=b.mode==='physical';
 const unchanged=()=>!closed&&cfg===old&&cfg.station_id===scope&&cfg.token===token&&!pairingBusy&&!revoked&&cfg.paused;
  try{
   P.check(cfg.station_id&&cfg.token&&!revoked&&cfg.endpoint,'station_setup_incomplete',409);
   P.check(cfg.paused,'queue_already_running',409);if(physical){P.check((process.platform==='win32'&&fs.existsSync(native))||typeof options.print==='function','native_printer_unavailable',409);P.check(b.confirmation==='ENABLE PHYSICAL PRINTING','physical_confirmation_required',409);}
   if(spooling||syncing||active)noteDiagnostic('queue_mode','waiting_for_activity');
   const deadline=Date.now()+(options.queueResumeWaitMs??15000);
   while(spooling||syncing||active){P.check(unchanged(),'queue_configuration_changed',409);P.check(Date.now()<deadline,'queue_resume_wait_timeout',409);await new Promise(r=>setTimeout(r,50));}
   P.check(unchanged(),'queue_configuration_changed',409);
   P.check(cfg.profiles.some(p=>physical?!isTestProfile(p):isTestProfile(p)),physical?'configure_physical_profile_first':'configure_test_profile_first',409);
   P.check(!activeRows("SELECT * FROM jobs WHERE state IN ('submitting','submitted_unconfirmed','outcome_unknown')").length,'resolve_pending_prints_before_rehearsal',409);
   queueModePhase='checking_cloud';noteDiagnostic('queue_mode','checking_cloud');
   const info=await cloudCall(cfg,'/v1/station/config');P.check(info.station.id===scope&&info.station.event_id===cfg.event_id&&info.print_public_key===cfg.public_key,'cloud_identity_changed',409);
   const list=await cloudCall(cfg,physical?'/v1/station/queue-review':'/v1/station/jobs');
   P.check(unchanged(),'queue_configuration_changed',409);P.check(!spooling&&!syncing&&!active,'wait_for_station_activity',409);
   if(physical){
    P.check(list.complete,'review_cloud_queue_before_physical',409);
    const plan=physicalPlan(list);
    P.check(!plan.uncertain.length&&!plan.incomplete.length&&!plan.conflicts.length,'resolve_pending_prints_before_physical',409);
    P.check(typeof b.review_hash==='string'&&b.review_hash===plan.review_hash,'physical_queue_changed_review_again',409);
   }else{
    P.check(!list.jobs.some(j=>!ledger.get(j.id)&&!isTestJob(j))&&!activeRows("SELECT * FROM jobs WHERE state IN ('ready','receiving','failed_before_submit','authorization_expired')").some(r=>!isTestJob(JSON.parse(r.spec))),'resolve_non_test_jobs_first',409);
   }
   P.check(!activeRows("SELECT * FROM jobs WHERE state IN ('submitting','submitted_unconfirmed','outcome_unknown')").length,'resolve_pending_prints_before_rehearsal',409);
   if(!physical)P.check((list.total??list.jobs.length)<20,'review_cloud_queue_before_rehearsal',409);
   saveSettings({...cfg,paused:false,simulation:!physical});noteDiagnostic('queue_mode','resumed');return send(res,200,{ok:true});
  }catch(e){noteDiagnostic('queue_mode',e instanceof P.ProtocolError?e.code:'other_error');throw e;}
  finally{queueModeBusy=false;queueModePhase='idle';}
 }
 if(p==='/api/settings'&&req.method==='POST'){const b=await jsonBody(req,1048576);P.check(!pairingBusy,'station_pairing_busy',409);P.check(!cfg.repair_event_id||b.paused&&b.simulation,'pause_and_wait_before_repair',409);P.check(typeof b.paused==='boolean'&&typeof b.simulation==='boolean','invalid_settings');const endpoint=privateEndpoint(b.endpoint);P.check(Array.isArray(b.profiles),'invalid_profiles');const safe=Profiles.normalize(b.profiles,cfg.profiles);for(const p of safe)if(!cfg.profiles.some(x=>x.id===p.id))P.check(p.revision>(cfg.profileRevisions[p.id]||0),'retired_profile_revision_must_increase',409);
 P.check((b.paused||!cfg.paused)&&(!cfg.simulation||b.simulation),'use_guarded_queue_mode',409);
 if(!b.simulation)P.check(process.platform==='win32'&&fs.existsSync(native)||typeof options.print==='function','native_printer_unavailable',409);
 // The old settings editor cannot create or mutate managed profiles. Their own endpoint validates installed Windows paper sizes.
 for(const p of safe)if(Profiles.mode(p)!=='legacy'){const old=cfg.profiles.find(x=>x.id===p.id);P.check(old&&P.stable(old)===P.stable(p),'use_printer_manager',409);}
 for(const p of cfg.profiles)if(Profiles.mode(p)!=='legacy')P.check(safe.some(x=>x.id===p.id),'refresh_printer_manager_first',409);
 saveSettings({...nextProfiles(safe),endpoint,paused:b.paused,simulation:b.simulation});return send(res,200,{ok:true});}
 if(p==='/api/print-integrity'&&req.method==='GET'){
  const rows=ledger.all('SELECT state,count(*) n FROM jobs GROUP BY state'),counts=Object.fromEntries(rows.map(x=>[x.state,x.n]));
  const danger=ledger.all("SELECT id,state,updated,attention,report_error,reported,revision FROM jobs WHERE state IN ('submitting','submitted_unconfirmed','outcome_unknown') OR reported<revision ORDER BY updated DESC LIMIT 100");
  return send(res,200,{event_id:cfg.event_id||null,station_id:cfg.station_id||null,
   generated_at:Date.now(),paused:!!cfg.paused,simulation:!!cfg.simulation,cloud_status:lastCloud,
   queue:counts,operator_attention:danger.map(x=>({...x,action:['submitting','submitted_unconfirmed','outcome_unknown'].includes(x.state)?'CHECK_PAPER_FIRST':'REPORT_PENDING'})),
   warning:'Neither submitting nor submitted_unconfirmed establishes paper completion. Confirm ONLY after inspecting physical output. No automatic resubmission of unknown jobs.'});
 }
 if(p==='/api/job-action'&&req.method==='POST'){const b=await jsonBody(req),r=ledger.get(b.id);P.check(r,'job_not_found',404);if(b.action==='review_legacy_capture'){P.check(cfg.paused&&!queueModeBusy&&b.confirmation==='KEEP ORIGINAL PHYSICAL REQUEST'&&sameScope(JSON.parse(r.spec))&&localPublic(r).legacy_capture_review,'legacy_capture_review_required',409);const j=JSON.parse(r.spec),p=profileFor(j);P.check(!isTestProfile(p)&&r.offset===j.bytes&&fs.statSync(ledger.asset(j.id)).size===j.bytes&&await hashFile(ledger.asset(j.id))===j.sha256,'local_image_corrupt',409);P.check(cfg.paused&&!queueModeBusy&&ledger.get(r.id).revision===r.revision,'queue_configuration_changed',409);ledger.db.prepare('UPDATE jobs SET profile=? WHERE id=?').run(JSON.stringify({...JSON.parse(r.profile),simulation:false,explicit_mode_v2:true}),r.id);ledger.state(r.id,'ready','legacy_capture_reviewed');}else if(b.action==='confirm'){P.check(['submitted_unconfirmed','outcome_unknown'].includes(r.state),'job_not_confirmable',409);ledger.state(r.id,'operator_confirmed');}else if(b.action==='cancel'){P.check(['receiving','ready','failed_before_submit','authorization_expired'].includes(r.state),'cannot_cancel_submitted_print',409);ledger.state(r.id,'cancelled');}else if(b.action==='retry'){P.check(['failed_before_submit','authorization_expired'].includes(r.state),'manual_review_required',409);
 const j=JSON.parse(r.spec);if(r.state==='failed_before_submit'&&r.attention==='native_submission_needs_review')P.check(r.reported>=r.revision,'sync_failed_before_submit_first',409);P.check(sameScope(j)&&!revoked&&!pairingBusy,'historical_job_no_retry',409);P.check(r.expires>Date.now(),'refresh_authorization_before_retry',409);profileFor(j);
>>>>>>> Stashed changes
 P.check(!(cfg.revoked_devices||[]).includes(j.device_id),'device_revoked',403);
 if(cfg.permissions){const perm=cfg.permissions.find(x=>x.id===j.device_id);P.check(perm?.print&&perm.station_id===cfg.station_id&&j.copies<=perm.max_copies,'printing_not_authorized',403);}P.check(!localPublic(r).legacy_capture_review,'legacy_capture_review_required',409);ledger.state(r.id,'ready');}else throw new P.ProtocolError('invalid_action');return send(res,200,{ok:true});}
 if(p==='/api/cleanup'&&req.method==='POST'){await jsonBody(req);let n=0;for(const r of ledger.all("SELECT * FROM jobs WHERE state IN ('simulated','operator_confirmed','cancelled') AND reported>=revision")){await fsp.rm(ledger.asset(r.id),{force:true});n++;}return send(res,200,{removed_files:n,note:'Durable job identities were retained.'});}
 if(p==='/api/sync'&&req.method==='POST'){await jsonBody(req);await sync();return send(res,200,{ok:true,connection:lastCloud});}
 throw new P.ProtocolError('not_found',404);
 }
 async function claimPending(res){const v=cfg.pending,a=await cloudCall(cfg,'/v1/pairings/claim',{id:v.id,secret:v.secret,claim_secret:v.claim_secret,credential_hash:P.hash(v.credential),client_id:v.client_id},'');cfg.pending.code=a.code;cfg.pending.kind=a.kind;persist();P.check(a.kind==='station','phone_invitation_not_station',409);send(res,200,a);}
 const ui=http.createServer(handle(uiRoute));ui.requestTimeout=60000;ui.headersTimeout=10000;
<<<<<<< Updated upstream
 async function spool(){if(closed||cfg.paused||spooling||revoked)return;spooling=true;try{const r=ledger.all("SELECT * FROM jobs WHERE state='ready' ORDER BY created LIMIT 1")[0];if(!r)return;const j=JSON.parse(r.spec);if(r.expires<=Date.now()){ledger.state(j.id,'authorization_expired','refresh_permission_then_operator_retry');lastCloud='A print authorization expired; other ready jobs continue.';return;}if((cfg.revoked_devices||[]).includes(j.device_id)){ledger.state(j.id,'failed_before_submit','device_revoked');return;}if(cfg.permissions){const p=cfg.permissions.find(x=>x.id===j.device_id);if(!p?.print||p.station_id!==cfg.station_id||j.copies>p.max_copies){ledger.state(j.id,'failed_before_submit','printing_not_authorized');return;}}
 try{profileFor(j);}catch{ledger.state(j.id,'failed_before_submit','profile_changed_reselect');return;}
 try{P.check(fs.statSync(ledger.asset(j.id)).size===j.bytes&&await hashFile(ledger.asset(j.id))===j.sha256,'local_image_corrupt');}catch{ledger.state(j.id,'failed_before_submit');return;}
 if(closed||cfg.paused||revoked||ledger.get(j.id).state!=='ready')return;
 if(JSON.parse(r.profile).simulation){ledger.state(j.id,'simulated');return;}
=======
 async function spool(){if(closed||cfg.paused||spooling||revoked||pairingBusy||queueModeBusy||!cfg.token)return;spooling=true;try{const r=activeRows("SELECT * FROM jobs WHERE state='ready' ORDER BY created").find(r=>!cfg.simulation||isTestProfile(JSON.parse(r.profile)));if(!r)return;const j=JSON.parse(r.spec);if(r.expires<=Date.now()){ledger.state(j.id,'authorization_expired','refresh_permission_then_operator_retry');lastCloud='A print authorization expired; other ready jobs continue.';return;}if((cfg.revoked_devices||[]).includes(j.device_id)){ledger.state(j.id,'failed_before_submit','device_revoked');return;}if(cfg.permissions){const p=cfg.permissions.find(x=>x.id===j.device_id);if(!p?.print||p.station_id!==cfg.station_id||j.copies>p.max_copies){ledger.state(j.id,'failed_before_submit','printing_not_authorized');return;}}
 try{profileFor(j);}catch{ledger.state(j.id,'failed_before_submit','profile_changed_reselect');return;}
 try{P.check(fs.statSync(ledger.asset(j.id)).size===j.bytes&&await hashFile(ledger.asset(j.id))===j.sha256,'local_image_corrupt');}catch{ledger.state(j.id,'failed_before_submit');return;}
 if(closed||cfg.paused||revoked||ledger.get(j.id).state!=='ready')return;
 const savedProfile=JSON.parse(r.profile),outputMode=Profiles.mode(savedProfile);
 // Test-mode profiles are never allowed to cross the physical submission boundary.
 if(outputMode==='pdf'){
  try{PDF.writePDF(root,j.id,fs.readFileSync(ledger.asset(j.id)),savedProfile,j.copies);ledger.state(j.id,'simulated','pdf_generated_no_paper');}
  catch(e){ledger.state(j.id,'failed_before_submit',e instanceof P.ProtocolError?e.code:'pdf_output_write_failed');}return;
 }
 if(outputMode==='simulation'){ledger.state(j.id,'simulated');return;}
 if(cfg.simulation)return;
 // Legacy physical rows captured under simulation require manual decision; never silently print them.
 if(savedProfile.simulation&&!savedProfile.explicit_mode_v2){ledger.state(j.id,'failed_before_submit','legacy_simulation_capture_review');return;}
>>>>>>> Stashed changes
 // Commit BEFORE calling the driver; a crash after this line becomes unknown.
 ledger.state(j.id,'submitting');
 const descriptor={id:j.id,file:ledger.asset(j.id),copies:j.copies,profile:JSON.parse(r.profile)};
 const file=path.join(root,'native-job-'+j.id+'.json');let child=null;
 try{
  const work=options.print?Promise.resolve().then(()=>options.print(descriptor)):(()=>{
   saveFile(file,descriptor);
   return new Promise((resolve,reject)=>{child=spawn(native,['--print',file],{windowsHide:true,stdio:'ignore'});
    child.once('error',e=>reject(Object.assign(e,{beforeSubmit:true})));
    child.once('exit',code=>code===0?resolve():reject(Object.assign(Error('native_print_uncertain'),{beforeSubmit:code===20})));});
  })();
  await require('./submission-watchdog.cjs').bounded(work,options.printTimeoutMs??180000,()=>{try{child?.kill('SIGKILL');}catch{}});
  if(ledger.get(j.id).state==='submitting')ledger.state(j.id,'submitted_unconfirmed');
 }catch(e){
  if(ledger.get(j.id).state==='submitting')ledger.state(j.id,e.beforeSubmit?'failed_before_submit':'outcome_unknown',e.code==='native_print_timeout'?'native_print_timeout':'native_submission_needs_review');
  if(e.code==='native_print_timeout'){cfg.paused=true;lastCloud='Native print timed out. Queue paused; verify paper before any retry.';persist();}
 }finally{await fsp.rm(file,{force:true});}

 }finally{spooling=false;}}
<<<<<<< Updated upstream
 async function sync(){if(syncing||closed||!cfg.token)return;syncing=true;try{
 const info=await cloudCall(cfg,'/v1/station/config');P.check(info.station.id===cfg.station_id&&info.station.event_id===cfg.event_id,'cloud_identity_changed',409);P.check(info.print_public_key===cfg.public_key,'cloud_signing_identity_changed',409);revoked=false;cfg.revoked_devices=info.revoked_devices;cfg.permissions=info.permissions;cfg.cloud_seen=Date.now();cfg.cloudRevision=info.station.revision;
 if(cfg.endpoint){const hb=await cloudCall(cfg,'/v1/station/heartbeat',{revision:cfg.cloudRevision,profiles:P.profiles(cfg.profiles),endpoint:cfg.endpoint,certificate_sha256:certHash,paused:cfg.paused});cfg.cloudRevision=hb.revision;}
=======
 async function sync(){if(syncing||closed||pairingBusy||queueModeBusy||!cfg.token)return;syncing=true;try{
 const info=await cloudCall(cfg,'/v1/station/config');P.check(info.station.id===cfg.station_id&&info.station.event_id===cfg.event_id,'cloud_identity_changed',409);P.check(info.print_public_key===cfg.public_key,'cloud_signing_identity_changed',409);revoked=false;delete cfg.cloud_revoked;cfg.revoked_devices=info.revoked_devices;cfg.permissions=info.permissions;cfg.cloud_seen=Date.now();cfg.cloudRevision=info.station.revision;
 if(cfg.endpoint){const hb=await cloudCall(cfg,'/v1/station/heartbeat',{revision:cfg.cloudRevision,profiles:P.profiles(cfg.profiles),endpoint:cfg.endpoint,certificate_sha256:certHash,paused:cfg.paused,queue_mode:cfg.paused?'paused':cfg.simulation?'rehearsal':'physical'});cfg.cloudRevision=hb.revision;published={station_id:cfg.station_id,checked_at:Date.now(),profiles:hb.profiles};}
>>>>>>> Stashed changes
 // Renew only the expiry of ready jobs whose original profile and current permission still match.
 for(const ready of ledger.all("SELECT * FROM jobs WHERE state IN ('ready','authorization_expired')")){const j=JSON.parse(ready.spec),p=cfg.permissions.find(x=>x.id===j.device_id);if(p?.print&&p.station_id===cfg.station_id&&j.copies<=p.max_copies&&cfg.profiles.some(x=>x.id===j.profile_id&&x.revision===j.profile_revision)&&!cfg.revoked_devices.includes(j.device_id))ledger.db.prepare('UPDATE jobs SET expires=? WHERE id=?').run(Date.now()+12*3600000,j.id);}
 persist();
 // Sync our ledger before fetching the queue. A LAN receipt suppresses stale cloud delivery.
 let reportFailures=0,fileFailures=0;
<<<<<<< Updated upstream
 for(const r of ledger.all('SELECT * FROM jobs WHERE reported<revision AND report_next<=? ORDER BY updated LIMIT 50',Date.now())){
  try{await cloudCall(cfg,'/v1/station/jobs/report',{job:JSON.parse(r.spec),state:r.state,revision:r.revision});ledger.markReported(r.id,r.revision);}
  catch(e){if(e.status===401||e.code==='cloud_identity_changed'||e.code==='cloud_signing_identity_changed')throw e;ledger.reportFailed(r.id,e.code);reportFailures++;}
 }
 if(!cfg.paused){const list=await cloudCall(cfg,'/v1/station/jobs');for(const remote of list.jobs){const spec=Object.fromEntries(['id','event_id','device_id','station_id','sha256','bytes','profile_id','profile_revision','copies'].map(k=>[k,remote[k]]));const perm=cfg.permissions.find(x=>x.id===spec.device_id);if(!perm?.print||perm.station_id!==cfg.station_id)continue;
 let row=ledger.get(spec.id);if(row&&row.state!=='receiving')continue;
 try{P.allowed(spec,{...perm,device_id:spec.device_id,event_id:cfg.event_id,station_id:cfg.station_id,profiles:P.profiles(cfg.profiles)});row=ledger.put(spec,{...profileFor(spec),simulation:cfg.simulation},Date.now()+12*3600000);await lock(spec.id,async()=>{const r=await fetch(cfg.cloud+'/v1/station/jobs/'+spec.id+'/file',{headers:{Authorization:'Bearer '+cfg.token},redirect:'error',signal:AbortSignal.timeout(90000)});P.check(r.ok,'cloud_print_file_unavailable',r.status);const tmp=ledger.asset(spec.id)+'.cloud';let fh,n=0;try{fh=await fsp.open(tmp,'w',0o600);const h=crypto.createHash('sha256');for await(const b of r.body){n+=b.length;P.check(n<=spec.bytes,'cloud_asset_too_large');h.update(b);await fh.write(b);}P.check(n===spec.bytes&&h.digest('hex')===spec.sha256,'cloud_asset_checksum_mismatch');await fh.sync();await fh.close();fh=null;await fsp.rename(tmp,ledger.asset(spec.id));row=ledger.offset(spec.id,n);await finish(row);}finally{await fh?.close();await fsp.rm(tmp,{force:true});}});}catch(e){if(e.status===401)throw e;fileFailures++;lastCloud=e.code||'cloud_file_retry';}
 }}const pending=ledger.all('SELECT count(*) n FROM jobs WHERE reported<revision')[0].n;lastCloud=pending||fileFailures?'Connected; '+pending+' receipt(s) pending, '+fileFailures+' file retry/review(s)':'Connected';
 }catch(e){lastCloud=e.code||'Cloud unavailable; local queue retained';if(e.status===401||e.code==='cloud_signing_identity_changed'||e.code==='cloud_identity_changed'){revoked=true;cfg.paused=true;persist();}}
=======
 for(const r of activeRows('SELECT * FROM jobs WHERE reported<revision AND report_next<=? ORDER BY updated',Date.now()).slice(0,50)){
  try{const j=JSON.parse(r.spec),report={job:j,state:r.state,revision:r.revision};
   if(r.state==='failed_before_submit'&&r.attention==='native_submission_needs_review')report.before_submit=true;
   if(['ready','submitting','submitted_unconfirmed','outcome_unknown','simulated','operator_confirmed'].includes(r.state)&&r.offset===j.bytes){try{if(fs.statSync(ledger.asset(r.id)).size===j.bytes&&await hashFile(ledger.asset(r.id))===j.sha256){report.asset_sha256=j.sha256;report.asset_bytes=j.bytes;}}catch{}}
   await cloudCall(cfg,'/v1/station/jobs/report',report);ledger.markReported(r.id,r.revision);}
  catch(e){if(e.status===401||e.code==='cloud_identity_changed'||e.code==='cloud_signing_identity_changed')throw e;ledger.reportFailed(r.id,e.code);reportFailures++;}
 }
 // Reading the queue is harmless while paused; only asset transfer and spool remain gated.
 const list=await cloudCall(cfg,'/v1/station/jobs');cloudQueue={station_id:cfg.station_id,checked_at:Date.now(),waiting:waitingJobs(list),error:null};
 if(!cfg.paused){const deliver=cfg.simulation?await cloudCall(cfg,'/v1/station/jobs?mode=test'):list;for(const remote of deliver.jobs){if(cfg.paused)break;const spec=Object.fromEntries(['id','event_id','device_id','station_id','sha256','bytes','profile_id','profile_revision','copies'].map(k=>[k,remote[k]]));const perm=cfg.permissions.find(x=>x.id===spec.device_id);if(!perm?.print||perm.station_id!==cfg.station_id)continue;
 let row=ledger.get(spec.id);if(row&&row.state!=='receiving'||cfg.simulation&&!isTestJob(spec))continue;
 try{P.allowed(spec,{...perm,device_id:spec.device_id,event_id:cfg.event_id,station_id:cfg.station_id,profiles:P.profiles(cfg.profiles)});row=ledger.put(spec,{...profileFor(spec),simulation:isTestJob(spec),explicit_mode_v2:true},Date.now()+12*3600000);await lock(spec.id,async()=>{const r=await fetch(cfg.cloud+'/v1/station/jobs/'+spec.id+'/file',{headers:{Authorization:'Bearer '+cfg.token},redirect:'error',signal:AbortSignal.timeout(90000)});P.check(r.ok,'cloud_print_file_unavailable',r.status);const tmp=ledger.asset(spec.id)+'.cloud';let fh,n=0;try{fh=await fsp.open(tmp,'w',0o600);const h=crypto.createHash('sha256');for await(const b of r.body){n+=b.length;P.check(n<=spec.bytes,'cloud_asset_too_large');h.update(b);await fh.write(b);}P.check(n===spec.bytes&&h.digest('hex')===spec.sha256,'cloud_asset_checksum_mismatch');await fh.sync();await fh.close();fh=null;await fsp.rename(tmp,ledger.asset(spec.id));row=ledger.offset(spec.id,n);await finish(row);}finally{await fh?.close();await fsp.rm(tmp,{force:true});}});}catch(e){if(e.status===401)throw e;fileFailures++;lastCloud=e.code||'cloud_file_retry';}
 }}cloudQueue.waiting=waitingJobs(list);const pending=activeRows('SELECT * FROM jobs WHERE reported<revision').length;lastCloud=pending||fileFailures?'Connected; '+pending+' receipt(s) pending, '+fileFailures+' file retry/review(s)':'Connected';
 }catch(e){noteDiagnostic('cloud_sync',e instanceof P.ProtocolError?e.code:'other_error');cloudQueue={...scopedQueue(),station_id:cfg.station_id,error:e.code||'cloud_unavailable'};lastCloud=e.code||'Cloud unavailable; local queue retained';if(e.status===401||e.code==='cloud_signing_identity_changed'||e.code==='cloud_identity_changed'){revoked=true;cfg.cloud_revoked=true;cfg.paused=true;persist();}}
>>>>>>> Stashed changes
 finally{syncing=false;}}
 let timer;
 return {lan,ui,ledger,get config(){return cfg;},uiSecret,certificateHash:certHash,spool,sync,start:async()=>{await new Promise(r=>lan.listen(options.lanPort??54173,options.lanHost||'0.0.0.0',r));await new Promise(r=>ui.listen(options.uiPort??54172,'127.0.0.1',r));if(!options.noTimers)timer=setInterval(()=>{spool().catch(()=>{});if(Date.now()-(cfg.last_sync_attempt||0)>5000){cfg.last_sync_attempt=Date.now();sync().catch(()=>{});}},1000);return {ui:'http://127.0.0.1:'+ui.address().port+'/#'+uiSecret};},close:async()=>{closed=true;clearInterval(timer);while(spooling||syncing||active||queueModeBusy)await new Promise(r=>setTimeout(r,20));await Promise.all([new Promise(r=>lan.close(r)),new Promise(r=>ui.close(r))]);ledger.close();}};
}
module.exports={createStation,jsonBody,hashFile,saveFile};
