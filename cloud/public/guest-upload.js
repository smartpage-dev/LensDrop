'use strict';
(async function(){const t=location.pathname.split('/').at(-1),by=id=>document.getElementById(id);let config=null,preview=null,busy=false;
 function notice(msg){by('notice').textContent=msg;}
 function state(){const file=by('photo').files?.[0];by('submit').disabled=busy||!config||!by('consent').checked||!file||file.type!=='image/jpeg'||file.size>config.max_bytes||file.size<128;}
 by('photo').addEventListener('change',()=>{if(preview)URL.revokeObjectURL(preview);const f=by('photo').files?.[0];by('preview').hidden=!f;if(f){preview=URL.createObjectURL(f);by('preview').src=preview;}state();});
 by('consent').addEventListener('change',state);
 try{const r=await fetch('/v1/u/'+t,{cache:'no-store'});if(!r.ok)throw Error('Upload QR is not active. Ask event staff for a current link.');config=await r.json();by('eventName').textContent=config.event_name;notice('Choose a JPEG and confirm permission. Photos remain private until reviewed.');}
 catch(e){by('eventName').textContent='Upload unavailable';notice(e.message);return;}state();
 by('submit').onclick=async()=>{const f=by('photo').files?.[0];if(!f||busy||!by('consent').checked)return;busy=true;state();notice('Checking JPEG and uploading… Keep this page open until a receipt appears.');
 try{if(f.size>config.max_bytes||f.type!=='image/jpeg')throw Error('Choose a JPG under 12 MB.');
  const raw=await f.arrayBuffer(),hash=await crypto.subtle.digest('SHA-256',raw),sha=[...new Uint8Array(hash)].map(x=>x.toString(16).padStart(2,'0')).join('');
  const r=await fetch('/v1/u/'+t+'/photos',{method:'POST',headers:{'Content-Type':'image/jpeg','X-Upload-SHA256':sha,'X-Request-Id':crypto.randomUUID()},body:f});
  const data=await r.json();if(!r.ok)throw Error(data.error||'Upload not confirmed; check your connection.');
  notice('Submitted for private review · 已提交待審核。Event staff control Album and Slideshow publication.');
  by('photo').value='';by('consent').checked=false;if(preview)URL.revokeObjectURL(preview);preview=null;by('preview').hidden=true;
 }catch(e){notice('Not confirmed: '+e.message+' Your local original was not removed.');}
 finally{busy=false;state();}};
 window.addEventListener('pagehide',()=>{if(preview)URL.revokeObjectURL(preview);});
})();
