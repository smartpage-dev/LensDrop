'use strict';
// Synthetic data only; never accesses a deployed event.
const fs=require('node:fs'),os=require('node:os'),path=require('node:path'),crypto=require('node:crypto'),assert=require('node:assert/strict'),{execFileSync}=require('node:child_process');
const repo=path.resolve(__dirname,'../../../..');
const {fixture,P,adminKey}=require(path.join(repo,'cloud/tests/h5-fixture.cjs'));
const {createStation}=require(path.join(repo,'clients/print-station/src/station.cjs'));
(async()=>{const f=await fixture(),st=await f.enroll('station'),dev=await f.enroll('phone'),root=fs.mkdtempSync(path.join(os.tmpdir(),'lensdrop-pdf-rehearsal-'));
execFileSync('openssl',['req','-x509','-newkey','rsa:2048','-nodes','-keyout',path.join(root,'station-key.pem'),'-out',path.join(root,'station-cert.pem'),'-days','2','-subj','/CN=localhost','-addext','subjectAltName=IP:127.0.0.1'],{stdio:'ignore'});
const jpg=await f.jpeg('#396a7b'),init=await f.call('/v1/uploads',{client_id:crypto.randomUUID(),filename:'PDF-rehearsal.jpg',size:jpg.length,sha256:P.hash(jpg),archive_private:true},dev.token);assert.equal(init.status,201,JSON.stringify(init));
const put=await fetch(f.base+'/v1/uploads/'+init.body.upload_id+'/chunks?offset=0',{method:'POST',headers:{Authorization:'Bearer '+dev.token,'Content-Type':'application/octet-stream','X-Chunk-SHA256':P.hash(jpg)},body:jpg});assert.equal(put.status,200,await put.text());const done=await f.call('/v1/uploads/'+init.body.upload_id+'/complete',{},dev.token);assert.equal(done.status,200,JSON.stringify(done));const photo=done.body.receipt.photo_id;
const station=createStation({root,config:{cloud:f.base,token:st.token,station_id:st.id,event_id:f.event.id,label:'PDF rehearsal station',public_key:st.print_public_key,profiles:[],endpoint:'https://192.168.10.20:54173',paused:true,simulation:true,testLoopback:true},save:()=>{},lanPort:0,uiPort:0,lanHost:'127.0.0.1',noTimers:false,freeReserve:0,print:()=>{throw Error('unexpected_physical_output');}});const urls=await station.start();await station.sync();
console.log(JSON.stringify({base:f.base,key:adminKey,event:f.event.id,station:st.id,photo,ui:urls.ui,root}));
process.on('SIGTERM',async()=>{await station.close();await f.close();fs.rmSync(root,{recursive:true,force:true});process.exit(0);});
})().catch(e=>{console.error(e);process.exit(1);});
