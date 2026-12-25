'use strict';
// Add/rotate a photographer account without echoing or logging secrets.
const fs=require('node:fs'),path=require('node:path'),crypto=require('node:crypto'),core=require('../src/gateway-core.cjs');
const file=path.resolve(process.env.LENSDROP_CAMERA_GATEWAY_CONFIG||'camera-gateway.json');
const mode=process.argv[2];
async function main(){if(!['add','rotate','disable'].includes(mode))throw Error('Usage: node tools/account.cjs add|rotate|disable USERNAME (set env for secrets)');
 const username=process.argv[3];core.check(/^[A-Za-z0-9_-]{3,50}$/.test(username||''),'invalid_username');
 const cfg=JSON.parse(fs.readFileSync(file,'utf8'));const a=cfg.accounts.find(x=>x.username===username);
 if(mode==='add'){core.check(!a,'account_exists');for(const k of ['LENSDROP_CAMERA_PASSWORD','LENSDROP_GATEWAY_DEVICE_TOKEN','LENSDROP_GATEWAY_DEVICE_ID','LENSDROP_GATEWAY_EVENT_ID','LENSDROP_GATEWAY_CLOUD_URL'])core.check(process.env[k],k+'_required');
  const salt=crypto.randomBytes(16).toString('hex');cfg.accounts.push({username,salt,password_hash:core.passwordHash(process.env.LENSDROP_CAMERA_PASSWORD,salt),
   device_token:process.env.LENSDROP_GATEWAY_DEVICE_TOKEN,device_id:process.env.LENSDROP_GATEWAY_DEVICE_ID,event_id:process.env.LENSDROP_GATEWAY_EVENT_ID,
   cloud_origin:process.env.LENSDROP_GATEWAY_CLOUD_URL,enabled:true});
 }else{core.check(a,'account_missing');if(mode==='rotate'){core.check(process.env.LENSDROP_CAMERA_PASSWORD,'LENSDROP_CAMERA_PASSWORD_required');a.salt=crypto.randomBytes(16).toString('hex');a.password_hash=core.passwordHash(process.env.LENSDROP_CAMERA_PASSWORD,a.salt);}
 else a.enabled=false;}
 core.validateConfig(cfg);await core.atomicJSON(file,cfg);console.log('Account '+mode+' saved. Credentials are not printed; restart the gateway.');}
main().catch(e=>{console.error(e.code||e.message);process.exitCode=1;});
