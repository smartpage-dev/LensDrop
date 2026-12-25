'use strict';
// LAN ingestion core. Does not remove camera originals or queued spool files.
const fs=require('node:fs'), fsp=require('node:fs/promises'),path=require('node:path'),crypto=require('node:crypto');
const CHUNK=1024*1024,MAX_FILE=64*1024*1024;
const hash=b=>crypto.createHash('sha256').update(b).digest('hex');
const delay=ms=>new Promise(r=>setTimeout(r,ms));
function check(ok,code){if(!ok){const e=new Error(code);e.code=code;throw e;}}
function validateConfig(c){
 check(c&&c.schema===1&&Array.isArray(c.accounts)&&c.accounts.length>0,'config_invalid');
 check(c.transport==='ftps'||(c.transport==='ftp'&&process.env.LENSDROP_EXPLICIT_INSECURE_FTP_LAN==='I_ACCEPT_PLAINTEXT_LAN_RISK'),'ftps_required');
 check(typeof c.bind==='string'&&/^(?:127\.0\.0\.1|0\.0\.0\.0|(?:10|192\.168)\.(?:\d{1,3}\.){1,2}\d{1,3}|172\.(?:1[6-9]|2\d|3[01])\.(?:\d{1,3}\.){1,2}\d{1,3})$/.test(c.bind),'bind_ipv4_required');
 check(Number.isInteger(c.port)&&c.port>=1024&&c.port<65536,'port_invalid');
 check(typeof c.pasv_address==='string'&&/^[0-9.]{7,15}$/.test(c.pasv_address),'pasv_address_required');
 check(Number.isInteger(c.pasv_min)&&Number.isInteger(c.pasv_max)&&c.pasv_min>=1024&&c.pasv_max<=65535&&c.pasv_max-c.pasv_min>=3,'pasv_ports_invalid');
 if(c.transport==='ftps')check(c.tls_key&&c.tls_cert&&fs.existsSync(c.tls_key)&&fs.existsSync(c.tls_cert),'ftps_certificate_required');
 const names=new Set();for(const a of c.accounts){
  check(typeof a.username==='string'&&/^[A-Za-z0-9_-]{3,50}$/.test(a.username)&&!names.has(a.username),'account_name_invalid');names.add(a.username);
  check(/^[0-9a-f]{32}$/.test(a.salt||'')&&/^[0-9a-f]{128}$/.test(a.password_hash||''),'account_hash_invalid');
  check(typeof a.device_token==='string'&&a.device_token.length>=32&&a.device_token.length<256,'device_token_required');
  check(typeof a.cloud_origin==='string'&&/^https:\/\/[\w.-]+(?::\d+)?\/?$/.test(a.cloud_origin),'cloud_https_required');
  check(/^[a-f0-9-]{36}$/i.test(a.device_id||'')&&/^[a-f0-9-]{36}$/i.test(a.event_id||''),'account_scope_invalid');
 }
 return c;
}
function passwordHash(password,salt){return crypto.scryptSync(password,Buffer.from(salt,'hex'),64).toString('hex');}
function authenticate(accounts,username,password){const a=accounts.find(x=>x.username===username&&x.enabled!==false);
 const salt=a?.salt||'0'.repeat(32),wanted=Buffer.from(a?.password_hash||'0'.repeat(128),'hex');
 const actual=Buffer.from(passwordHash(String(password||''),salt),'hex');
 return crypto.timingSafeEqual(actual,wanted)?a||null:null;
}
function privateDir(root,segment){check(/^[a-zA-Z0-9_-]+$/.test(segment),'unsafe_directory');return path.join(root,segment);}
function stableId(username,fileSha,deviceId='',eventId=''){const b=hash(JSON.stringify([username,deviceId,eventId,fileSha]));return `${b.slice(0,8)}-${b.slice(8,12)}-5${b.slice(13,16)}-a${b.slice(17,20)}-${b.slice(20,32)}`;}
async function atomicJSON(filename,obj){const temp=filename+'.'+crypto.randomUUID()+'.part';await fsp.writeFile(temp,JSON.stringify(obj,null,2)+'\n',{flag:'wx',mode:0o600});
 try{const f=await fsp.open(temp,'r+');try{await f.sync();}finally{await f.close();}await fsp.rename(temp,filename);}finally{await fsp.rm(temp,{force:true});}}
async function stage(root,a,file){
 const base=await fsp.realpath(privateDir(path.join(root,'intake'),a.username));const source=await fsp.realpath(file);
 check(path.dirname(source)===base,'outside_account_root');check(/\.jpe?g$/i.test(path.basename(source)),'jpeg_only');
 const st=await fsp.stat(source);check(st.isFile()&&st.size>0&&st.size<=MAX_FILE,'jpeg_size_invalid');
 check(Date.now()-st.mtimeMs>=7000,'file_not_stable');
 const dataHash=crypto.createHash('sha256');let size=0;
 const handle=await fsp.open(source,'r');try{
  const head=Buffer.alloc(3);await handle.read(head,0,3,0);check(head[0]===0xff&&head[1]===0xd8&&head[2]===0xff,'jpeg_signature_invalid');const tail=Buffer.alloc(2);await handle.read(tail,0,2,Math.max(0,st.size-2));check(st.size>=4&&tail[0]===0xff&&tail[1]===0xd9,'jpeg_incomplete_end_marker');
  for await (const part of handle.createReadStream()){size+=part.length;check(size<=MAX_FILE,'jpeg_size_invalid');dataHash.update(part);}
 }finally{await handle.close();}
 const after=await fsp.stat(source);check(size===st.size&&after.size===st.size&&after.mtimeMs===st.mtimeMs,'source_changed');
 const sha=dataHash.digest('hex'),id=stableId(a.username,sha,a.device_id,a.event_id),dir=path.join(root,'spool'),record=path.join(root,'jobs',id+'.json'),spool=path.join(dir,id+'.jpg');
 if(fs.existsSync(record))return JSON.parse(await fsp.readFile(record,'utf8'));
 const tmp=spool+'.'+crypto.randomUUID()+'.part';try{await fsp.copyFile(source,tmp,fs.constants.COPYFILE_EXCL);
  const afterCopy=await fsp.stat(source);check(afterCopy.size===size&&afterCopy.mtimeMs===st.mtimeMs,'source_changed');
  const h=await fsp.open(tmp,'r+');try{await h.sync();}finally{await h.close();}
  await fsp.rename(tmp,spool);
 }finally{await fsp.rm(tmp,{force:true});}
 const job={schema:1,id,username:a.username,device_id:a.device_id,event_id:a.event_id,filename:path.basename(source),
  sha256:sha,size,spool,stage:'pending',attempts:0,offset:0,created:Date.now(),next_attempt:0};
 await atomicJSON(record,job);return job;
}
async function readResult(response){const data=await response.text();let parsed;try{parsed=JSON.parse(data);}catch{throw Error('invalid_cloud_response');}
 if(!response.ok){const e=new Error(typeof parsed.error==='string'?parsed.error:'cloud_http_'+response.status);e.retryable=response.status>=500||[408,429].includes(response.status)||response.status===409&&['upload_busy','offset_mismatch'].includes(e.message);e.http_status=response.status;throw e;}
 return parsed;}
async function post(a,route,body,isChunk=false,fetcher=fetch){const b=isChunk?body:Buffer.from(JSON.stringify(body));
 const r=await fetcher(a.cloud_origin.replace(/\/$/,'')+route,{method:'POST',headers:{Authorization:'Bearer '+a.device_token,
  'Content-Type':isChunk?'application/octet-stream':'application/json',...(isChunk?{'X-Chunk-SHA256':hash(b)}:{})},body:b,signal:AbortSignal.timeout(60000)});
 return readResult(r);}
async function upload(a,job,fetcher=fetch,onProgress=()=>{}){
 check(a.username===job.username&&a.device_id===job.device_id&&a.event_id===job.event_id,'job_scope_mismatch');
 const info=await post(a,'/v1/uploads',{client_id:job.id,filename:job.filename,size:job.size,sha256:job.sha256,archive_private:true,ingest_source:'camera_gateway'},false,fetcher);
 check(info.sha256===job.sha256&&info.size===job.size,'cloud_receipt_conflict');
 let r=info,offset=info.offset;check(Number.isSafeInteger(offset)&&offset>=0&&offset<=job.size,'invalid_cloud_offset');
 const f=await fsp.open(job.spool,'r');try{while(r.state!=='complete'&&offset<job.size){check(offset%CHUNK===0,'invalid_cloud_offset');
  const size=Math.min(CHUNK,job.size-offset),bytes=Buffer.alloc(size),{bytesRead}=await f.read(bytes,0,size,offset);check(bytesRead===size,'spool_truncated');
  r=await post(a,`/v1/uploads/${info.upload_id}/chunks?offset=${offset}`,bytes,true,fetcher);
  check(r.offset>offset&&r.offset<=job.size,'invalid_cloud_progress');offset=r.offset;onProgress(offset);
 }}finally{await f.close();}
 if(r.state!=='complete')r=await post(a,`/v1/uploads/${info.upload_id}/complete`,{},false,fetcher);
 check(r.state==='complete'&&r.receipt?.sha256===job.sha256&&r.receipt?.bytes===job.size&&typeof r.receipt?.photo_id==='string','unverified_cloud_receipt');
 return {photo_id:r.receipt.photo_id,upload_id:r.upload_id,verified_at:Date.now()};
}
async function processJob(root,job,account,fetcher=fetch){const record=path.join(root,'jobs',job.id+'.json');if(['uploaded','attention'].includes(job.stage))return job;
 try{const result=await upload(account,job,fetcher);const done={...job,...result,stage:'uploaded',last_error:null,offset:job.size};await atomicJSON(record,done);return done;
 }catch(e){const permanent=e.retryable===false||['job_scope_mismatch','cloud_receipt_conflict','spool_truncated','invalid_cloud_offset','invalid_cloud_progress','unverified_cloud_receipt'].includes(e.code);const failed={...job,stage:permanent?'attention':'retry',attempts:(job.attempts||0)+1,next_attempt:Date.now()+Math.min(120000,1000*(2**Math.min(7,(job.attempts||0)+1))),last_error:String(e.code||e.message).slice(0,100)};await atomicJSON(record,failed);return failed;}}
async function ensureDirs(root,accounts){for(const sub of ['intake','jobs','spool','seen'])await fsp.mkdir(path.join(root,sub),{recursive:true,mode:0o700});
 for(const a of accounts)await fsp.mkdir(privateDir(path.join(root,'intake'),a.username),{recursive:true,mode:0o700});}
async function workerPass(root,accounts,fetcher=fetch){let staged=0,verified=0,retry=0;
 for(const a of accounts.filter(x=>x.enabled!==false)){
  const dir=privateDir(path.join(root,'intake'),a.username);
  for(const entry of await fsp.readdir(dir,{withFileTypes:true})){if(!entry.isFile()||!(/\.jpe?g$/i.test(entry.name)))continue;
   const source=path.join(dir,entry.name),seenFile=path.join(root,'seen',hash(JSON.stringify([a.username,a.event_id,a.device_id,entry.name]))+'.json');
   try{const stat=await fsp.stat(source);if(!stat.isFile())continue;
    let prior=null;try{prior=JSON.parse(await fsp.readFile(seenFile,'utf8'));}catch{}
    if(prior&&stat.size===prior.size&&stat.mtimeMs===prior.mtimeMs&&stat.birthtimeMs===prior.birthtimeMs&&(prior.attention||fs.existsSync(path.join(root,'jobs',prior.job_id+'.json'))))continue;
    const job=await stage(root,a,source);await atomicJSON(seenFile,{job_id:job.id,size:stat.size,mtimeMs:stat.mtimeMs,birthtimeMs:stat.birthtimeMs});staged++;
   }catch(e){const code=e.code||e.message;if(['jpeg_incomplete_end_marker','jpeg_signature_invalid','jpeg_size_invalid'].includes(code)){try{const st=await fsp.stat(source);await atomicJSON(seenFile,{attention:code,size:st.size,mtimeMs:st.mtimeMs,birthtimeMs:st.birthtimeMs});}catch{}retry++;}else if(!['file_not_stable','source_changed'].includes(code))retry++;}}
 }
 for(const file of (await fsp.readdir(path.join(root,'jobs'))).filter(x=>/^[a-f0-9-]{36}\.json$/.test(x))){
  let job;try{job=JSON.parse(await fsp.readFile(path.join(root,'jobs',file),'utf8'));}catch{retry++;continue;}
  if(job.stage==='uploaded'||job.stage==='attention'||job.next_attempt>Date.now())continue;
  const a=accounts.find(x=>x.enabled!==false&&x.username===job.username&&x.device_id===job.device_id&&x.event_id===job.event_id);
  if(!a){retry++;continue;}
  const done=await processJob(root,job,a,fetcher);if(done.stage==='uploaded')verified++;else retry++;
 }
 return {staged,verified,retry};}
module.exports={CHUNK,MAX_FILE,check,validateConfig,passwordHash,authenticate,stableId,stage,upload,processJob,workerPass,ensureDirs,atomicJSON,delay};
