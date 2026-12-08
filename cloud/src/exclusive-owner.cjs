'use strict';
// A separate SQLite rollback-journal DB holds an OS-backed exclusive lock for
// the entire writer lifetime. PID markers remain for offline legacy migration.
const {DatabaseSync}=require('node:sqlite'),fs=require('node:fs'),path=require('node:path'),crypto=require('node:crypto');
function acquire(root,markerName){const marker=path.join(root,markerName),nonce=crypto.randomUUID();let lease,owned=false;
 function close(){try{if(owned&&JSON.parse(fs.readFileSync(marker,'utf8')).nonce===nonce)fs.unlinkSync(marker);}catch{}try{lease?.close();}catch{}}
 try{lease=new DatabaseSync(marker+'.owner.sqlite');lease.exec('PRAGMA busy_timeout=0; PRAGMA journal_mode=DELETE; BEGIN EXCLUSIVE;');}
 catch(e){close();const err=new Error('data_directory_writer_locked');err.code='data_directory_writer_locked';throw err;}
 try{
  if(fs.existsSync(marker)){let prior;try{prior=JSON.parse(fs.readFileSync(marker,'utf8'));}catch{throw Error('legacy_lock_requires_offline_review');}
   if(prior.protocol!==2){let alive=true;if(!Number.isSafeInteger(prior.pid)||prior.pid<=0)throw Error('legacy_lock_requires_offline_review');try{process.kill(prior.pid,0);}catch(e){if(e.code==='ESRCH')alive=false;}if(alive)throw Error('legacy_lock_requires_offline_review');}
   fs.unlinkSync(marker); // exclusive v2 lease held; legacy live locks are never broken automatically
  }
  fs.writeFileSync(marker,JSON.stringify({protocol:2,pid:process.pid,nonce}),{flag:'wx',mode:0o600});owned=true;return {close};
 }catch(e){close();throw e;}
}
module.exports={acquire};
