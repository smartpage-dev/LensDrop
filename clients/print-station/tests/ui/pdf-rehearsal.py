"""Real Chromium test of station UI, Cloud Admin Photo Desk, and local PDF output."""
import json, subprocess, os, sys, urllib.request, tempfile, re, base64, urllib.error
from pathlib import Path
from playwright.sync_api import sync_playwright
here=Path(__file__).resolve().parent
proc=subprocess.Popen(['node',str(here/'pdf-rehearsal-seed.cjs')],stdout=subprocess.PIPE,text=True)
try:
 c=json.loads(proc.stdout.readline()); errors=[]
 def check(label): print('PASS '+label,flush=True)
 def cloud(route):
  req=urllib.request.Request(c['base']+route,headers={'Authorization':'Bearer '+c['key']});return json.load(urllib.request.urlopen(req,timeout=10))
 def load_ui(page,base,pub,token=None):
  url=base+('/#'+token if token else '/admin')
  html=(pub/'index.html').read_text();scripts=re.findall(r'<script src="/([^"\n]+)"\s*></script>',html);html=re.sub(r'<script src="/[^"\n]+"\s*></script>','',html);html=re.sub(r'<link rel="stylesheet" href="/([^"]+)">',lambda m:'<style>'+(pub/m[1]).read_text()+'</style>',html);page.set_content(html)
  op=urllib.request.build_opener(urllib.request.ProxyHandler({}))
  def bridge(route,opts):
   req=urllib.request.Request(base+route,data=base64.b64decode(opts['body']) if opts.get('body') is not None else None,headers=opts['headers'],method=opts['method'])
   try:r=op.open(req,timeout=15)
   except urllib.error.HTTPError as e:r=e
   return {'status':r.status,'headers':dict(r.headers),'body':base64.b64encode(r.read()).decode()}
  page.expose_function('__backend',bridge)
  page.evaluate('''()=>{const store=new Map();Object.defineProperty(window,'localStorage',{value:{getItem:k=>store.get(k)??null,setItem:(k,v)=>store.set(k,String(v)),removeItem:k=>store.delete(k)}});if(!crypto.randomUUID)crypto.randomUUID=()=>[4,2,2,2,6].map((n,i)=>Array.from(crypto.getRandomValues(new Uint8Array(n)),(x,j)=>(i===2&&j===0?(x&15)|64:i===3&&j===0?(x&63)|128:x).toString(16).padStart(2,'0')).join('')).join('-');window.fetch=async(path,opt={})=>{let bytes=opt.body===undefined?null:new TextEncoder().encode(opt.body);let raw=await __backend(String(path),{method:opt.method||'GET',headers:opt.headers||{},body:bytes===null?null:btoa(String.fromCharCode(...bytes))});return new Response(Uint8Array.from(atob(raw.body),c=>c.charCodeAt(0)),{status:raw.status,headers:raw.headers});};}''')
  for name in scripts:
   code=(pub/name).read_text().replace('location.origin',json.dumps(base))
   if token and name=='app.js':
    code='const $=x=>document.getElementById(x),secret='+json.dumps(token)+';'+code[code.index('let current='): ]
   page.add_script_tag(content=code)
  return 'instrumented browser + real backend'
 with sync_playwright() as pw:
  browser=pw.chromium.launch(executable_path=os.environ.get('CHROMIUM','/usr/bin/chromium'),headless=True,args=['--no-sandbox','--disable-dev-shm-usage','--no-proxy-server']);station=browser.new_page(accept_downloads=True);station.set_default_timeout(10000);station.on('pageerror',lambda e:errors.append(str(e)));station.on('dialog',lambda d:d.accept());
  print('STATION MODE',load_ui(station,c['ui'].split('/#')[0],here.parent.parent/'public',c['ui'].split('/#')[1]),flush=True);station.wait_for_function("document.querySelector('#guide-next').textContent.includes('Create & publish PDF profile')");station.screenshot(path=str(here/'station-guide.png'),full_page=True);check('setup guide resumes from existing paired identity');station.locator('button[data-target=printer]').click();station.wait_for_function("document.querySelector('#managedSave')&&!document.querySelector('#managedSave').disabled");station.locator('#managedSize').select_option('827,1169');station.locator('#managedSave').click();station.wait_for_function("document.querySelector('#managedStatus').textContent.includes('Local profile saved.')");
  assert station.locator('#managedSelect').input_value().startswith('pdf-');assert station.locator('#managedProfiles').inner_text().find('8.27')>=0;check('create A4 PDF profile and refresh DOM without null error')
  station.locator('#managedSize').select_option('400,600');station.locator('#managedSave').click();station.wait_for_function("document.querySelector('#managedStatus').textContent.includes('Local profile saved.')");assert station.locator('#managedWidth').input_value()=='400';assert station.locator('#managedHeight').input_value()=='600';pid=station.locator('#managedSelect').input_value();check('edit existing PDF profile to 4 x 6');station.locator('#quick-pdf').click();station.wait_for_function("document.querySelector('#quick-pdf-status').textContent.includes('Profile ready locally')");assert station.locator('#managedSelect').input_value()==pid;assert station.locator('#managedProfiles .manager-row').count()==1;check('quick PDF setup reuses existing profile')
  station.locator('#managedTest').click();station.wait_for_function("document.querySelector('#managedStatus').textContent.includes('PDF generated locally')");
  with station.expect_download() as d: station.get_by_role('button',name='Download test PDF').click()
  assert b'/MediaBox [0 0 288 432]' in Path(d.value.path()).read_bytes();check('local test download is a 4 x 6 PDF')
  station.locator('button[data-target=jobs]').click();station.wait_for_function("!document.querySelector('#quick-resume').disabled");station.locator('#quick-resume').click();station.wait_for_function("document.querySelector('#state').textContent.includes('RUNNING')");assert 'SAFE TEST MODE' in station.locator('#state').inner_text();check('guided resume with simulation safety retained')
  with station.expect_download() as d:station.locator('#quick-diagnostics').click()
  snapshot=json.loads(Path(d.value.path()).read_text());assert snapshot['schema']=='lensdrop.station.diagnostics/1' and snapshot['simulation'] and not snapshot['paused'];assert any(x['code']=='resumed' for x in snapshot['events']);assert c['ui'].split('/#')[1] not in json.dumps(snapshot);check('redacted local station diagnostic download')
  # Actual cloud Admin UI, not a mocked click or print endpoint.
  admin=browser.new_page();admin.set_default_timeout(15000);admin.on('pageerror',lambda e:errors.append(str(e)));admin.on('dialog',lambda d:d.accept());print('CLOUD MODE',load_ui(admin,c['base'],here.parent.parent.parent.parent/'cloud/public'),flush=True);admin.locator('#key').fill(c['key']);admin.locator('#key').press('Enter');admin.wait_for_function("document.querySelector('#opsMonitor .ops-summary').children.length>=10");assert admin.locator('.ops-nav .ops-phase').count()==4;assert admin.locator('.ops-nav button[role=tab]').count()==11;assert admin.locator('#opsMonitor .ops-summary').inner_text().find('PRINT CACHE')>=0;check('grouped Admin navigation and live operations monitor authenticate with Enter');admin.screenshot(path=str(here/'cloud-monitor.png'),full_page=True);admin.locator('button[data-target=print]').click();assert not admin.locator('#opsMonitor').is_visible();admin.wait_for_function("document.querySelectorAll('.desk-photo-card').length===1");admin.get_by_role('button',name='Refresh setup',exact=True).click();admin.locator('.desk-photo-card').get_by_role('button',name='View & prepare print').click();admin.wait_for_function("document.querySelector('.desk-preview-dialog .desk-print-fields')");
  box=admin.locator('.desk-preview-dialog');box.locator('summary').click() if box.locator('details').get_attribute('open') is None else None
  profiles=box.locator('.desk-print-fields select').nth(1);assert profiles.input_value()==pid;assert 'PDF test - 4x6' in profiles.inner_text();check('Cloud Photo Desk sees exact published PDF profile')
  box.get_by_role('button',name='Confirm ONE print request').click();admin.wait_for_function("!document.querySelector('.desk-preview-dialog[open]')");
  station.locator('button[data-target=jobs]').click();station.wait_for_function("document.querySelector('#jobs').textContent.includes('PDF generated (NO PAPER)')",timeout=30000);check('Cloud-selected photograph becomes nonphysical PDF job')
  with station.expect_download() as d:station.get_by_role('button',name='Download generated PDF').click()
  data=Path(d.value.path()).read_bytes();assert data.startswith(b'%PDF-') and b'/MediaBox [0 0 288 432]' in data and b'/Count 1' in data;check('queued PDF download has one 4 x 6 page')
  import time
  for _ in range(20):
   orders=cloud('/v1/events/'+c['event']+'/staff/orders')['orders'];
   if len(orders)==1 and orders[0]['state']=='simulated':break
   time.sleep(.5)
  assert len(orders)==1 and orders[0]['state']=='simulated' and not orders[0]['collected_at'];assert len(list(Path(c['root'],'pdf-output').glob('*.pdf')))==2 and (Path(c['root'],'pdf-output')/(orders[0]['id']+'.pdf')).is_file();check('one cloud order reported simulated, not collected')
  station.screenshot(path=str(here/'station-queue.png'),full_page=True);station.locator('#quick-pause').click();station.wait_for_function("document.querySelector('#state').textContent.includes('PAUSED')");admin.locator('.desk-photo-card').get_by_role('button',name='View & prepare print').click();admin.wait_for_function("document.querySelector('.desk-preview-dialog .desk-print-fields')");box=admin.locator('.desk-preview-dialog');box.locator('summary').click() if box.locator('details').get_attribute('open') is None else None;assert box.get_by_role('button',name='Confirm ONE print request').is_disabled();check('Cloud UI blocks new request while paused');
  assert not errors,errors;check('no uncaught browser errors');browser.close()
finally:
 proc.terminate();proc.wait(timeout=15)
