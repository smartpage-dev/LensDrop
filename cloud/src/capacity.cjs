'use strict';
const {HttpError,requireValue:need}=require('./store.cjs');
// Bounded FIFO admission. A queued request consumes no render slot; timeout never
// cancels an already-running durable commit. Sharp itself remains single-threaded.
function gate(limit,maxWaiters=16,waitMs=60000,code='server_busy'){
 let running=0;const waiting=[];
 function wake(){while(running<limit&&waiting.length){const x=waiting.shift();clearTimeout(x.timer);running++;x.resolve(release);}}
 function release(){running--;wake();}
 function acquire(){if(running<limit&&waiting.length===0){running++;return Promise.resolve(release);}need(waiting.length<maxWaiters,429,code);return new Promise((resolve,reject)=>{const x={resolve};x.timer=setTimeout(()=>{const i=waiting.indexOf(x);if(i>=0)waiting.splice(i,1);reject(new HttpError(429,code));},waitMs);waiting.push(x);});}
 return {async run(fn){const done=await acquire();try{return await fn();}finally{done();}},status(){return {running,waiting:waiting.length,limit,max_waiters:maxWaiters};}};
}
// Expiry releases ONLY the unreceived reservation. Already stored chunks and
// complete originals are never deleted by a timeout, and client IDs remain stable.
const TTL=6*3600000;
function usage(s,event,device=null,at=Date.now(),ttl=TTL){
 const cond=device?'event_id=? AND device_id=?':'event_id=?',args=device?[event,device]:[event];
 const stored=s.one('SELECT coalesce(sum(size),0) n FROM photos WHERE '+cond,...args).n;
 const pending=s.one("SELECT coalesce(sum(CASE WHEN updated>=? THEN size ELSE offset END),0) n,coalesce(sum(CASE WHEN updated<? THEN size-offset ELSE 0 END),0) expired_bytes,coalesce(sum(CASE WHEN updated<? AND offset<size THEN 1 ELSE 0 END),0) expired_count FROM uploads WHERE state='receiving' AND "+cond,at-ttl,at-ttl,at-ttl,...args);
 return {stored_bytes:stored,reserved_or_received_bytes:pending.n,expired_unreceived_bytes:pending.expired_bytes,expired_count:pending.expired_count,total:stored+pending.n};
}
function reserve(s,event,device,additional,eventCap,deviceCap,at=Date.now(),ttl=TTL){need(usage(s,event,null,at,ttl).total+additional<=eventCap,507,'event_quota_reached');if(device)need(usage(s,event,device,at,ttl).reserved_or_received_bytes+additional<=deviceCap,507,'device_upload_reservation_quota');}
function renew(s,u,eventCap,deviceCap,at=Date.now(),ttl=TTL){if(u.state!=='receiving')return u;if(u.updated<at-ttl)reserve(s,u.event_id,u.device_id,u.size-u.offset,eventCap,deviceCap,at,ttl);s.run('UPDATE uploads SET updated=? WHERE id=?',at,u.id);return {...u,updated:at};}
module.exports={gate,usage,reserve,renew,TTL};
