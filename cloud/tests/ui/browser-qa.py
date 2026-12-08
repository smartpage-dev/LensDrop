import json,subprocess,sys,os,re,base64,urllib.request
from pathlib import Path
from playwright.sync_api import sync_playwright
root=Path(sys.argv[1]); work=Path(__file__).parent
proc=subprocess.Popen(['node',str(work/'browser-seed.cjs'),str(root)],stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,text=True,env={**os.environ,'NODE_PATH':'/opt/nvm/versions/node/v22.16.0/lib/node_modules'})
try:
 c=json.loads(proc.stdout.readline()); base=c['base']; key=c['key']; results=[]
 def ok(label):results.append(label);print('PASS '+label,flush=True)
 with sync_playwright() as pw:
  browser=pw.chromium.launch(executable_path='/usr/bin/chromium',headless=True,args=['--no-sandbox','--disable-dev-shm-usage','--no-proxy-server']); page=browser.new_page(viewport={'width':1440,'height':1000},accept_downloads=True);page.set_default_timeout(6000); errors=[];page.on('pageerror',lambda e:errors.append(str(e)))
  # Prefer real-origin navigation; use instrumented production scripts only if environment blocks local navigation.
  direct=True
  try:page.goto(base+'/admin-h51323-r1.html',wait_until='load',timeout=5000);assert page.locator('#key').count()==1
  except Exception:
   direct=False;page.close();page=browser.new_page(viewport={'width':1440,'height':1000},accept_downloads=True);page.set_default_timeout(6000);page.on('pageerror',lambda e:errors.append(str(e)));pub=root/'cloud/public';html=(pub/'index.html').read_text();scripts=re.findall(r'<script src="/([^\"]+)"\s*></script>',html);html=re.sub(r'<script src="/[^\"]+"\s*></script>','',html);html=re.sub(r'<link rel="stylesheet" href="/([^\"]+)">',lambda m:'<style>'+(pub/m[1]).read_text()+'</style>',html);page.set_content(html)
   op=urllib.request.build_opener(urllib.request.ProxyHandler({}));
   def bridge(route,opts):
    req=urllib.request.Request(base+route,data=base64.b64decode(opts['body']) if opts.get('body') is not None else None,headers=opts['headers'],method=opts['method'])
    try:r=op.open(req,timeout=8)
    except urllib.error.HTTPError as e:r=e
    return {'status':r.status,'headers':dict(r.headers),'body':base64.b64encode(r.read()).decode()}
   page.expose_function('__backend',bridge)
   page.evaluate('''()=>{window.fetch=async(path,opt={})=>{let bytes=opt.body===undefined?null:new TextEncoder().encode(opt.body);let raw=await __backend(String(path),{method:opt.method||'GET',headers:opt.headers||{},body:bytes===null?null:btoa(String.fromCharCode(...bytes))});return new Response(Uint8Array.from(atob(raw.body),c=>c.charCodeAt(0)),{status:raw.status,headers:raw.headers});};}''')
   for name in scripts:page.add_script_tag(content=(pub/name).read_text().replace('location.origin',json.dumps(base)))
  print('MODE '+('real-origin browser' if direct else 'instrumented browser + real backend'),flush=True)
  assert page.locator('#adminWorkspaceBuild').inner_text()=='Admin workspace R1 · 11 sections loaded';assert page.locator('.luce-layout .ops-tab').count()==11;ok('R1 workspace marker and eleven tabs')
  # Fail first audience load; retry must recover without allowing premature save.
  page.evaluate('''()=>{const original=window.LensDropAdmin.api;let failed=false;LensDropAdmin.api=async(...args)=>{if(!failed&&args[0].endsWith('/audiences')){failed=true;throw Error('Simulated temporary network failure');}return original(...args);};}''')
  page.locator('#key').fill(key);page.locator('#connect').click();page.locator('button[data-target=guest]').click();page.wait_for_function("document.querySelector('#guestMsg').textContent.includes('Unable to load')")
  assert page.locator('#saveAlbum').is_disabled() and page.locator('#saveGuest').is_disabled();ok('failed initialization leaves mutation controls disabled')
  page.locator('#refreshGuest').click();page.wait_for_function("!document.querySelector('#saveGuest').disabled");assert 'H5 test event' in page.locator('#guestEventName').inner_text();ok('retry recovers and selected event label is correct')
  page.locator('#guestEnabled').check();page.locator('#saveGuest').click();page.wait_for_function("document.querySelector('#guestUrl').value.includes('/u/') && !document.querySelector('#guestPng').disabled");assert page.locator('#guestUploadQr svg').count()==1;ok('save creates active upload URL and distinct QR')
  page.locator('#guestFull').click();assert page.locator('.guest-large-qr[open] svg').is_visible();page.locator('.guest-large-qr button').click();ok('large guest QR display opens and closes')
  with page.expect_download(timeout=6000) as download:page.locator('#guestPng').click()
  output=work/('qr-'+root.name+'.png');download.value.save_as(output);assert output.read_bytes().startswith(b'\x89PNG');ok('PNG export is valid PNG')
  page.locator('#guestAdminPanel').screenshot(path=str(work/('guest-'+root.name+'.png')))
  page.locator('button[data-target=photos]').click()
  # Existing ticket selected explicitly if both are present; simulate print without paper.
  page.locator('#photos tr').filter(has_text='alpha.jpg').get_by_role('button',name='Re-print QR ticket').click();page.wait_for_function("document.querySelector('.qr-ticket-dialog select').options.length===3");assert page.locator('.qr-ticket-dialog').get_by_role('button',name='Print one QR ticket').is_disabled();page.locator('.qr-ticket-dialog select').select_option(label='SINGLE · S0001');assert page.locator('.qr-ticket-paper svg').is_visible();page.evaluate('window.print=()=>{window.__printed=(window.__printed||0)+1}');page.locator('.qr-ticket-dialog').get_by_role('button',name='Print one QR ticket').click();page.wait_for_function('window.__printed===1');ok('photo table ticket requires explicit Single/Group selection and revalidates before print')
  page.locator('.qr-ticket-dialog').screenshot(path=str(work/('ticket-'+root.name+'.png')));page.locator('.qr-ticket-dialog').get_by_role('button',name='Close',exact=True).click()
  page.locator('button[data-target=print]').click();page.wait_for_function("document.querySelector('.desk-photographer-filter').options.length>=3");page.locator('.desk-photographer-filter').select_option(c['alpha']);page.wait_for_function("document.querySelectorAll('.desk-photo-card').length===1 && document.querySelector('.desk-photo-card').innerText.includes('alpha.jpg')");ok('Staff Photo Desk filters across photographer identity')
  page.locator('.desk-photo-card').get_by_role('button',name='Re-print QR ticket').click();page.wait_for_function("document.querySelector('.qr-ticket-dialog select').options.length===3");page.locator('.qr-ticket-dialog').get_by_role('button',name='Close',exact=True).click();ok('Staff Desk per-photo ticket is available')
  owners={'#h5-panel':'devices','#h5-station-panel':'queue','#h5-print-panel':'queue','#printRoutePanel':'queue','#cameraAdminPanel':'camera','#guestAdminPanel':'guest','#eventAlbumPanel':'projection','#h510Policy':'projection','#presentationPanel':'projection','#personalPanel':'delivery','#adminLiteGrants':'devices','#staffDesk':'print','#photos':'photos','#report':'diagnostics'}
  for selector,owner in owners.items():
   assert page.locator(selector).count()==1,(selector,'duplicate');assert page.locator(selector).evaluate("e=>e.closest('.ops-pane').id")==f'ops-{owner}'
  for tab in ['overview','setup','devices','photos','camera','delivery','guest','print','queue','projection','diagnostics']:
   page.locator(f'button[data-target={tab}]').click();assert page.locator('.ops-pane:not([hidden])').count()==1;assert page.locator('#ops-'+tab).is_visible()
  ok('all feature sections have one owner and one active pane')
  page.locator('button[data-target=overview]').click();page.screenshot(path=str(work/'admin-operations-desktop.png'),full_page=True);page.set_viewport_size({'width':390,'height':844});page.locator('button[data-target=guest]').click();assert page.evaluate('document.documentElement.scrollWidth<=innerWidth+2');page.screenshot(path=str(work/'admin-operations-mobile.png'),full_page=True);page.set_viewport_size({'width':1440,'height':1000});ok('responsive admin navigation at 390 px')
  page.locator('button[data-target=overview]').click();page.locator('#events').select_option(c['other']['id']);page.locator('button[data-target=guest]').click();page.wait_for_function("document.querySelector('#guestEventName').textContent.includes('Second event') && !document.querySelector('#saveGuest').disabled");assert page.locator('#guestUrl').input_value()=='';ok('switching events clears previous guest link')
  assert not errors,errors;ok('no uncaught browser JavaScript errors');browser.close()
 print(f'{len(results)} browser checks passed')
finally:
 proc.terminate();proc.wait(timeout=5)
