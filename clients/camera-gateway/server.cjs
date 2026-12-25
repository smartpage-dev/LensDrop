'use strict';
// FTPS is served ONLY on the photographer LAN; cloud uploads use HTTPS and dedicated device tokens.
const fs=require('node:fs'),path=require('node:path'),core=require('./src/gateway-core.cjs');
async function main(){const configPath=path.resolve(process.env.LENSDROP_CAMERA_GATEWAY_CONFIG||'camera-gateway.json');
 const cfg=core.validateConfig(JSON.parse(fs.readFileSync(configPath,'utf8'))),root=path.resolve(cfg.data_dir);
 if(root===path.dirname(configPath)||!path.isAbsolute(cfg.data_dir))throw Error('Private absolute gateway data_dir outside source directory required');
 await core.ensureDirs(root,cfg.accounts);
 // FTP server package is deliberately not installed into the Hostinger web app.
 const FtpSrv=require('ftp-srv');
 const options={url:`${cfg.transport}://${cfg.bind}:${cfg.port}`,anonymous:false,pasv_url:cfg.pasv_address,
  pasv_min:cfg.pasv_min,pasv_max:cfg.pasv_max,timeout:120000,
  blacklist:['DELE','RMD','RNFR','RNTO','APPE','SITE','MKD','REST'],
  ...(cfg.transport==='ftps'?{tls:{key:fs.readFileSync(cfg.tls_key),cert:fs.readFileSync(cfg.tls_cert)}}:{})};
 const server=new FtpSrv(options);
 server.on('login',({username,password,connection},resolve,reject)=>{
  const account=core.authenticate(cfg.accounts,username,password);
  if(!account)return reject(new Error('Invalid camera credentials'));
  const folder=path.join(root,'intake',account.username);
  connection.on('STOR',(error)=>{if(!error)wake();});
  resolve({root:folder,cwd:'/'});
 });
 server.on('server-error',({error})=>console.error('FTPS server issue:',error?.code||'error'));
 let running=false,pending=false,closing=false;
 async function pump(){if(running){pending=true;return;}running=true;try{const r=await core.workerPass(root,cfg.accounts);if(r.verified||r.retry)console.log(JSON.stringify({event:'gateway_queue',verified:r.verified,attention:r.retry}));}
  catch(e){console.error('Camera gateway queue error',e.code||e.message);}finally{running=false;if(pending&&!closing){pending=false;setImmediate(pump);}}}
 function wake(){if(!closing)void pump();}
 const interval=setInterval(wake,5000);await server.listen();
 console.log(JSON.stringify({event:'ftps_gateway_listening',transport:cfg.transport,port:cfg.port,accounts:cfg.accounts.length,note:'Camera files retained; cloud receipts verified.'}));wake();
 async function stop(){if(closing)return;closing=true;clearInterval(interval);await server.close();}
 for(const sig of ['SIGINT','SIGTERM'])process.on(sig,()=>stop().then(()=>process.exit(0),()=>process.exit(1)));
}
if(require.main===module)main().catch(e=>{console.error('Camera Gateway startup rejected:',e.code||e.message);process.exitCode=1;});
module.exports={main};
