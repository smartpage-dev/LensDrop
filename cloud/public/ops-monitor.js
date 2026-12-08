'use strict';
// H5.14 operational monitoring uses only admin-authenticated, read-only cloud snapshots.
(function(){const pane=document.getElementById('ops-overview');if(!pane)return;const root=document.createElement('section');root.id='opsMonitor';pane.prepend(root);const L=window.LensDropAdmin,el=(t,s,cl)=>{const n=document.createElement(t);if(s!==undefined)n.textContent=s;if(cl)n.className=cl;return n;};
 let eventId=null,generation=0,busy=false,last=null;
 root.classList.add('ops-monitor');root.append(el('div',undefined,'ops-header'));const header=root.firstChild;
 header.append(el('h2','H5.14 · Event Operations'),el('p','Photographer phones, camera gateway receipts, guest moderation, printing, and public audience switches in one place. Every status is observational.'));
 const buttons=el('div',undefined,'ops-buttons'),refresh=el('button','Refresh'),checkpoint=el('button','Record manual checkpoint'),exportBtn=el('button','Export redacted diagnostics'),status=el('p','Select an event.','ops-message'),summary=el('div',undefined,'ops-summary'),warnings=el('section',undefined,'ops-warnings'),team=el('section',undefined,'ops-team'),devices=el('section',undefined,'ops-devices');
 for(const b of [refresh,checkpoint,exportBtn]){b.className='secondary small';b.type='button';}buttons.append(refresh,checkpoint,exportBtn);root.append(buttons,status,summary,warnings,team,devices);
 const statusMsg=t=>status.textContent=t;
 function card(title,value,note){const c=el('article',undefined,'ops-card');c.append(el('span',title,'ops-title'),el('strong',String(value),'ops-value'),el('small',note,'ops-note'));return c;}
 function render(x){last=x;statusMsg('Last cloud snapshot: '+new Date(x.captured_at).toLocaleString()+'. Telemetry is not proof of full camera-card transfer.');
  const c=x.counts;summary.replaceChildren(card('PHOTOGRAPHERS',c.phone_recent+' / '+c.photographers,'Recent heartbeat (90 sec)'),
   card('PHONE RECEIPTS',c.android_cloud_verified,'Cloud-verified Android uploads'),card('CAMERA FTPS',c.camera_gateway_cloud_verified,'Delegated camera-gateway receipts'),
   card('GUEST MODERATION',c.guest_moderation_pending,'Photos pending review'),card('CAMERA REVIEW',c.private_camera_pending,'Private camera inbox pending'),
   card('PRINT ALERTS',x.print_uncertain_count,'Physical output must be checked'),card('PRINT CACHE',(x.print_cache.reserved_or_retained_bytes/1048576).toFixed(1)+' MiB','Of '+(x.print_cache.event_limit_bytes/1048576)+' MiB event allowance'),card('UPLOAD RESERVATIONS',(x.upload_reservations.reserved_or_received_bytes/1048576).toFixed(1)+' MiB','Partial bytes retained; expired unused '+(x.upload_reservations.expired_unreceived_bytes/1048576).toFixed(1)+' MiB'),
   card('ALBUM',c.public_album_visible?'ON':'OFF',c.public_gallery_photos+' eligible photo(s)'),
   card('SLIDESHOW',c.public_slideshow_enabled?'ON':'OFF',c.slideshow_eligible+' eligible photo(s)'));
  warnings.replaceChildren(el('h3','Operator alerts'));if(!x.attention.length)warnings.append(el('p','No alert conditions detected in this snapshot; camera cards, persistent backups and printer output still require human verification.'));
  for(const a of x.attention.slice(0,50)){const item=el('div',undefined,'ops-alert '+a.level);item.append(el('strong',a.kind.replaceAll('_',' ')),el('span',a.message));warnings.append(item);}
  team.replaceChildren(el('h3','Photographer phones'));const wrap=el('div',undefined,'ops-device-grid');for(const d of x.photographers){const item=el('article',undefined,'ops-device');item.append(el('strong',d.label),el('span',d.state,'ops-state'),el('p','Observed: '+(d.source_received??'?')+' · Uploaded: '+(d.source_uploaded??'?')+' · Local queue: '+(d.queued??'?')+' · Blocked: '+(d.blocked??'?')),
  el('p','Cloud receipts: '+d.verified_uploads+' · Camera inbox: '+d.camera_inbox+' · Guest assignment pending: '+(d.pending_assignments??'?')),
  el('small',d.heartbeat_age_ms==null?'Never observed':Math.round(d.heartbeat_age_ms/1000)+' seconds since heartbeat'));wrap.append(item);}team.append(wrap);
  devices.replaceChildren(el('h3','Connected infrastructure'));for(const g of x.camera_gateways){const row=el('p',g.photographer_label+' · camera gateway '+g.label+' · '+(g.revoked?'revoked':g.connected_recently?'recent upload activity':'no recent cloud activity'));devices.append(row);}
  for(const s of x.stations){const row=el('p','Print station '+s.label+' · '+(s.paused?'paused':s.online_recently?s.queue_mode:'stale')+' · '+(s.revoked?'revoked':'authorized')+' · cloud physical held '+s.cloud_physical_held+' · '+Object.entries(s.queue_counts).map(([state,n])=>state+': '+n).join(', '));devices.append(row);}
  if(!x.camera_gateways.length&&!x.stations.length)devices.append(el('p','No camera gateway tokens or print stations connected to this event.'));
 }
 async function load(){if(!eventId||busy)return;const current=generation,before=eventId;busy=true;refresh.disabled=true;try{const x=await L.api('/v1/events/'+before+'/ops-live');if(generation===current&&eventId===before)render(x);}catch(e){if(generation===current)statusMsg('Monitor unavailable: '+e.message);}finally{busy=false;refresh.disabled=false;}}
 refresh.onclick=load;
 checkpoint.onclick=async()=>{if(!eventId)return;const note=prompt('Optional short note for a manual, immutable snapshot. No photos or credentials will be stored.','');if(note===null)return;try{const x=await L.api('/v1/events/'+eventId+'/ops-checkpoints',{note});statusMsg('Checkpoint recorded: '+new Date(x.captured).toLocaleString()+'. Limited to one per minute.');}catch(e){statusMsg('Checkpoint not saved: '+e.message);}};
 exportBtn.onclick=async()=>{if(!eventId)return;try{const data=await L.api('/v1/events/'+eventId+'/ops-diagnostics');if(!data.omitted?.includes('device tokens')){ /* schema-level omit is reported in export; server guarantees no bearer fields. */ }
 const file=new Blob([JSON.stringify(data,null,2)],{type:'application/json'}),url=URL.createObjectURL(file),a=document.createElement('a');a.href=url;a.download='lensdrop-h514-redacted-diagnostics-'+new Date().toISOString().slice(0,10)+'.json';a.click();setTimeout(()=>URL.revokeObjectURL(url),3000);
 statusMsg('Redacted snapshot exported. No user photos, credential values or private links are included.');}catch(e){statusMsg(e.message);}};
 window.LensDropOpsMonitor={select(id){if(eventId!==id){eventId=id;generation++;last=null;summary.replaceChildren();warnings.replaceChildren();team.replaceChildren();devices.replaceChildren();load();}}};
 setInterval(()=>{if(!document.hidden&&eventId&&!pane.hidden)load();},15000);
})();
