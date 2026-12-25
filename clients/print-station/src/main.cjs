'use strict';
const path=require('node:path'),fs=require('node:fs');
const {createStation}=require('./station.cjs');
const root=process.env.LENSDROP_STATION_DATA_DIR||path.join(process.env.LOCALAPPDATA||process.env.HOME,'LuceStudio','LensDropPrintStation');
(async()=>{const s=createStation({root});const info=await s.start();fs.writeFileSync(path.join(root,'ui-session.txt'),info.ui,{mode:0o600});console.log('LensDrop station ready. Use the Windows tray menu to open its local dashboard.');for(const signal of ['SIGINT','SIGTERM'])process.on(signal,()=>s.close().then(()=>process.exit(0)));})().catch(e=>{const code=['data_directory_writer_locked','legacy_lock_requires_offline_review'].includes(e.message)?e.message:e.code==='EADDRINUSE'?'port_in_use':e.code==='EACCES'||e.code==='EPERM'?'access_denied':'startup_failed';console.error('Print Station startup failed ['+code+']. Stop other instances; check permissions and ports. Never delete an active lock or queue.');process.exitCode=1;});
