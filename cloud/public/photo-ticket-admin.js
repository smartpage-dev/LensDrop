'use strict';
(()=>{
 const el=(tag,text,cls)=>{const n=document.createElement(tag);if(text!==undefined)n.textContent=text;if(cls)n.className=cls;return n;};
 async function open(eventId,photo){const L=window.LensDropAdmin;if(L.current().id!==eventId)throw Error('Select the original event first.');
  const dialog=el('dialog',undefined,'qr-ticket-dialog'),title=el('h2','Re-print existing guest QR ticket'),notice=el('p','Loading existing QR destinations…'),choices=el('select'),paper=el('div',undefined,'qr-ticket-paper'),print=el('button','Print one QR ticket'),close=el('button','Close','secondary');
  choices.setAttribute('aria-label','Existing guest QR destination');print.disabled=true;dialog.append(title,notice,choices,paper,print,close);document.body.append(dialog);close.onclick=()=>dialog.close();dialog.addEventListener('close',()=>dialog.remove());dialog.showModal();
  const route='/v1/events/'+eventId+'/staff/qr-tickets/'+photo.id;let records=[];
  function selected(){return records.find(r=>r.id===choices.value);}
  function url(r){if(!r||!/^\/p\/[a-f0-9]{32}$/.test(r.guest_path))throw Error('Invalid existing guest link.');return location.origin+r.guest_path;}
  function draw(){paper.replaceChildren();print.disabled=true;const r=selected();if(!r)return;const qr=el('div');qr.innerHTML=window.LensDropQR.toSvg(url(r));paper.append(el('strong',r.event_name),el('p',r.kind.toUpperCase()+' · '+r.label),qr,el('small','REF '+r.id.slice(0,8).toUpperCase()),el('p','Scan to view your photos'));print.disabled=false;}
  try{const result=await L.api(route);if(!dialog.open||L.current().id!==eventId)return;records=result.tickets;if(!records.length){notice.textContent='No released Single/Group QR for this photo. Assign and release the intended QR first. No new identity created.';return;}choices.add(new Option('Choose the intended Single or Group QR',''));for(const r of records)choices.add(new Option(r.kind.toUpperCase()+' · '+r.label,r.id));if(records.length===1)choices.value=records[0].id;notice.textContent='Existing QR only. Select the intended guest. Uses Windows/browser print dialog (select thermal printer); does not create a photo-print job or confirm paper output.';choices.onchange=draw;draw();
   print.onclick=async()=>{const r=selected();if(!r||print.disabled)return;print.disabled=true;choices.disabled=true;notice.textContent='Checking current QR permissions…';try{if(L.current().id!==eventId)throw Error('Event changed; reopen ticket.');const fresh=await L.api(route);if(!dialog.open)return;const match=fresh.tickets.find(x=>x.id===r.id&&x.guest_path===r.guest_path);if(!match||L.current().id!==eventId)throw Error('QR unavailable or changed. Close and reopen.');notice.textContent='Choose the QR-ticket printer in the browser print dialog. Confirm paper manually; never resubmit automatically.';window.print();}catch(e){notice.textContent=e.message;}finally{if(dialog.open){print.disabled=false;choices.disabled=false;}}};
  }catch(e){if(dialog.open)notice.textContent='Cannot prepare ticket: '+e.message;}
 }
 window.LensDropPhotoTicket={open};
})();
