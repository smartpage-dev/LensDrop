'use strict';
const test=require('node:test'),assert=require('node:assert/strict'),fs=require('node:fs'),os=require('node:os'),path=require('node:path'),crypto=require('node:crypto');
const c=require('../src/gateway-core.cjs');
test('FTPS credential isolation and deterministic stable upload identities',()=>{
 const salt=crypto.randomBytes(16).toString('hex'),account={username:'camera01',salt,password_hash:c.passwordHash('long-unique-secret',salt),enabled:true};
 assert.equal(c.authenticate([account],'camera01','long-unique-secret'),account);
 assert.equal(c.authenticate([account],'camera01','wrong'),null);
 assert.equal(c.authenticate([account],'camera02','long-unique-secret'),null);
 assert.equal(c.stableId('camera01','a'.repeat(64)),c.stableId('camera01','a'.repeat(64)));
 assert.notEqual(c.stableId('camera01','a'.repeat(64)),c.stableId('camera02','a'.repeat(64)));
 assert.notEqual(c.stableId('camera01','a'.repeat(64),'device-A','event-1'),c.stableId('camera01','a'.repeat(64),'device-A','event-2')); // never dedup across events
 assert.throws(()=>c.validateConfig({schema:1,transport:'ftp',accounts:[]}),/config_invalid/);
});
test('gateway stage preserves camera originals and records durable pending retry without declaring receipt',async()=>{
 const root=fs.mkdtempSync(path.join(os.tmpdir(),'lensdrop-ftp-'));
 try{const a={username:'cam1',event_id:crypto.randomUUID(),device_id:crypto.randomUUID()};await c.ensureDirs(root,[a]);
 const file=path.join(root,'intake','cam1','DSC001.jpg');fs.writeFileSync(file,Buffer.concat([Buffer.from([255,216,255,11]),Buffer.alloc(500,9)]));
 const old=new Date(Date.now()-10000);fs.utimesSync(file,old,old);
 const j=await c.stage(root,a,file);assert.equal(j.stage,'pending');
 const secondScope={...a,event_id:crypto.randomUUID()}; const other=await c.stage(root,secondScope,file); assert.notEqual(other.id,j.id,'same JPEG, different event must not collide');assert.equal(fs.existsSync(file),true);
 assert.equal(fs.existsSync(j.spool),true);assert.equal(j.id,(await c.stage(root,a,file)).id);
 const poor=await c.processJob(root,j,{...a,cloud_origin:'https://example.invalid',device_token:'x'.repeat(40)},async()=>{throw Error('fake network offline');});
 assert.equal(poor.stage,'retry');assert.equal(poor.attempts,1);assert.ok(fs.existsSync(j.spool));assert.equal(fs.existsSync(file),true);
 assert.ok(fs.existsSync(path.join(root,'jobs',j.id+'.json')));
 }finally{fs.rmSync(root,{recursive:true,force:true});}
});
