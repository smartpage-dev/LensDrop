'use strict';
// H5.13: UI for scoped camera gateway delegation and private inbox review.
(function(){
 const root=document.getElementById('cameraAdminPanel');if(!root)return;
 const ui=id=>root.querySelector('#'+id),L=window.LensDropAdmin;
 let eventId=null,devices=[],urls=[];
 function el(tag,content){const node=document.createElement(tag);if(content!==undefined)node.textContent=content;return node;}
 function message(msg){ui('cameraMessage').textContent=msg;}
 function clearUrls(){for(const url of urls)URL.revokeObjectURL(url);urls=[];}
 function selected(){return ui('cameraDevice').value;}
 function refill(){const s=ui('cameraDevice'),current=s.value;s.replaceChildren();for(const d of devices.filter(x=>!x.revoked&&!x.admin_archived)){
 const o=el('option',d.label+' · '+d.id.slice(0,8));o.value=d.id;s.add(o);}if(devices.some(d=>d.id===current))s.value=current;}
 async function refresh(){if(!eventId)return;clearUrls();const [list,grants]=await Promise.all([L.api('/v1/events/'+eventId+'/camera-inbox'),selected()?L.api('/v1/devices/'+selected()+'/camera-gateway-tokens'):Promise.resolve({tokens:[]})]);
 const photoList=ui('cameraPhotos');photoList.replaceChildren();message(list.count+' private camera photo(s). Nothing is automatically released.');
 for(const p of list.photos){const c=el('article');c.className='device';const title=el('p',p.photographer+' · '+p.filename+' · '+p.status);c.append(title);
 const img=el('img');img.alt='Private camera photo preview';img.loading='lazy';img.width=128;img.height=110;img.style.objectFit='contain';c.append(img);
 L.asset('/v1/photos/'+p.photo_id+'/thumb').then(async response=>{if(!response.ok)throw Error('preview unavailable');const blob=await response.blob();if(!c.isConnected)return;const url=URL.createObjectURL(blob);urls.push(url);img.src=url;}).catch(()=>{});
 const button=el('button','Mark reviewed (private)');button.className='secondary small';button.onclick=async()=>{button.disabled=true;try{await L.api('/v1/events/'+eventId+'/camera-inbox/'+p.photo_id+'/ack',{});await refresh();}catch(e){message(e.message);}finally{button.disabled=false;}};
 c.append(button);photoList.append(c);}
 const tokens=ui('cameraTokens');tokens.replaceChildren();for(const g of grants.tokens){const item=el('div');item.append(el('span',g.label+' · '+g.id.slice(0,8)+' · '+(g.revoked?'Revoked':'Active')));
 if(!g.revoked){const revoke=el('button','Revoke gateway token');revoke.className='secondary small';revoke.onclick=async()=>{if(!confirm('Revoke this CAMERA gateway token? Android pairing is unaffected. Pending gateway jobs will retry until reconfigured.'))return;try{await L.api('/v1/camera-gateway-tokens/'+g.id+'/revoke',{});await refresh();}catch(e){message(e.message);}};item.append(revoke);}tokens.append(item);}
 }
 root.innerHTML='<h2>Camera FTPS gateway · H5.13</h2><p class="muted">An upload-only gateway token is linked to the selected photographer; the camera uses a different FTPS login. Cloud credentials are never printed on a QR. Files enter a private review inbox.</p><p id="cameraMessage" role="status">Select an event.</p><label for="cameraDevice">Photographer identity</label><select id="cameraDevice"></select><label for="cameraLabel">Gateway label</label><input id="cameraLabel" maxlength="80" value="Camera FTPS gateway"><div class="actions"><button id="cameraCreate">Create upload-only gateway token (one-time)</button><button id="cameraRefresh" class="secondary">Refresh inbox</button></div><pre id="cameraSecret" hidden></pre><h3>Gateway token grants</h3><div id="cameraTokens"></div><h3>Private camera photo inbox</h3><div id="cameraPhotos"></div>';
 ui('cameraDevice').onchange=()=>refresh().catch(e=>message(e.message));
 ui('cameraRefresh').onclick=()=>refresh().catch(e=>message(e.message));
 ui('cameraCreate').onclick=async()=>{if(!eventId||!selected())return;const b=ui('cameraCreate');b.disabled=true;
 try{if(!confirm('Create a scoped camera gateway token for '+ui('cameraDevice').selectedOptions[0]?.textContent+'? The existing Android token and QR identity remain unchanged.'))return;
 const response=await L.api('/v1/devices/'+selected()+'/camera-gateway-tokens',{label:ui('cameraLabel').value});
 const box=ui('cameraSecret');box.hidden=false;box.textContent='One-time CAMERA GATEWAY HTTPS credential — store securely in Windows, never in the camera or GitHub:\n'+JSON.stringify(response,null,2);
 await refresh();message('Upload-only gateway token created. Save it securely before hiding this page.');
 }catch(e){message(e.message);}finally{b.disabled=false;}};
 window.LensDropCameraAdmin={select(next,rows){if(next!==eventId){eventId=next;ui('cameraSecret').hidden=true;ui('cameraSecret').textContent='';}devices=rows||[];refill();refresh().catch(e=>message(e.message));}};
})();
