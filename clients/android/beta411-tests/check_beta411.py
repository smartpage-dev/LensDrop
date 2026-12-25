from pathlib import Path
import re,sqlite3
p=Path('app/src/main/java/app/lensdrop/transfer')
r=lambda f:(p/(f+'.java')).read_text()
u=r('usb/UsbDeskActivity');d=r('usb/DirectPtpSession');w=r('WatchLedger');g=r('UsbAutomaticGuest');l=r('UsbAutoLedger');a=r('usb/AutoIntake');pr=r('PrintActivity')
checks={
'worker boundary observes raced interrupt before any switch': 'if(raced!=null){count++;last=android.os.SystemClock.elapsedRealtime();schedule.observed(last,raced.objectAdded());observeAutomatic(raced,ready,intake,log,start);continue;}' in d and 'if(!reader.quiescent())throw new IOException("Group boundary interrupt' in d and 'if(!stop.getAsBoolean()&&!intake.hasPending()&&switchDue.getAsBoolean())switchGroup.sample()' in d,
'no UI polling activation while camera acquiring': 'if(!acquiring)applyGroupSwitch();' in u and 'this::groupSwitchDue,this::applyGroupSwitch' in u,
'pending handles and quiet retained': 'observedTargets.isEmpty()' in u and 'pending==0&&GroupSwitch411.quiet' in u and 'GroupSwitch411.quiet(last,boundaryNow)' in d,
'only one request; explicit cancel': 'if(groupSwitch!=null||!canRequestGroupSwitch())return' in u and 'Cancel switch' in u,
'pause, finish, destruction cancel pending': all(x in u for x in ['onPause(){foreground=false;cancelGroupSwitch(null)','requestStop(){cancelGroupSwitch(null)','onDestroy(){dead=true;abort=true;cancelGroupSwitch(null)','finally{liveArmed=false;cancelGroupSwitch(null)']),
'known rejected capture blocks live switches': 'groupBoundaryUnsafe=true;cancelGroupSwitch(null)' in u and '!groupBoundaryUnsafe&&pending==0' in u,
'owner pinned at notification, durable before copy': 'observedTargets.put(handle,target);journal.record("CONFIG",handle,"observedTarget="+target)' in u and 'target=observedTargets.get(handle)' in u and 'copy.structure,snap,auto,target' in u and 'Objects.equals(delivery,c.getString(2))' in l,
'history separate from active, explicit resume': 'shownGroup=history!=null?history:target' in u and 'requestGroupSwitch(displayedGroup)' in u and 'usbResume(scope,id)' in g,
'resume scoped/open group; no new QR or jobs': 'u.scope=? AND u.id=? AND g.kind=\'group\' AND g.state=\'open\'' in w and 'String usbResume' in w and 'newGroup():inlineGuest.resumeGroup(req.target)' in u,
'conservative overlap only explicitly enabled, no new fast delay': 'otherOverlap&&current.verifiedPanasonicOverlap411()' in u and 'AcquisitionOptions.delay(quick&&current.verifiedS9(),attempt)' in u and 'delayMs!=AcquisitionOptions.CONSERVATIVE_MS' in d,
'full original shape validated before sampled preview': 'PrintProfilePolicy.validateSource(profile.getString("id"),bounds.outWidth,bounds.outHeight)' in pr and 'PrintProfilePolicy.plan(id,sourceWidth,sourceHeight,w,h)' in pr,
}
for k,v in checks.items():assert v,k;print('PASS',k)
# Run the exact resume SELECT + UPDATE SQL on SQLite with isolated scope and immutable job fixtures.
body=w[w.index('String usbResume('):w.index('JSONArray usbToSync(')]
select=re.search(r'rawQuery\("([^"]+)"',body).group(1)
updates=re.findall(r'execSQL\("([^"]+)"',body)
assert len(updates)==2
c=sqlite3.connect(':memory:');c.executescript("CREATE TABLE usb_auto_groups(scope TEXT,id TEXT PRIMARY KEY,active INTEGER,created INTEGER);CREATE UNIQUE INDEX usb_one_receiver ON usb_auto_groups(scope) WHERE active=1;CREATE TABLE guest_groups(id TEXT PRIMARY KEY,scope TEXT,kind TEXT,state TEXT,guest_path TEXT);CREATE TABLE jobs(id TEXT,scope TEXT,delivery_id TEXT,state TEXT);")
for scope,id,active,state,kind in [('s','A',1,'open','group'),('s','B',0,'open','group'),('s','C',0,'open','group'),('s','X',0,'cancelled','group'),('s','Y',0,'open','single'),('other','Z',1,'open','group')]:
 c.execute('INSERT INTO usb_auto_groups VALUES(?,?,?,0)',(scope,id,active));c.execute('INSERT INTO guest_groups VALUES(?,?,?,?,?)',(id,scope,kind,state,'/p/'+id))
c.commit()
def resume(scope,id):
 try:
  with c:
   if not c.execute(select,(scope,id)).fetchone():raise ValueError('not open USB group in scope')
   c.execute(updates[0],(scope,));c.execute(updates[1],(scope,id))
  return True
 except ValueError:return False
def active(scope):return c.execute('SELECT id FROM usb_auto_groups WHERE scope=? AND active=1',(scope,)).fetchone()[0]
def add_photo(id):
 c.execute('INSERT INTO jobs VALUES(?,?,?,?)',(id,'s',active('s'),'pending'));c.commit()
for id in ['a1','a2']:add_photo(id)
assert resume('s','B');add_photo('b1');assert resume('s','A');add_photo('a3');assert resume('s','C');add_photo('c1')
for bad in ['X','Y','Z','missing']:
 assert not resume('s',bad) and active('s')=='C' and active('other')=='Z'
assert c.execute('SELECT id,delivery_id FROM jobs ORDER BY rowid').fetchall()==[('a1','A'),('a2','A'),('b1','B'),('a3','A'),('c1','C')]
assert c.execute("SELECT guest_path FROM guest_groups WHERE id='A'").fetchone()[0]=='/p/A'
print('PASS exact receiver resume SQL: A-B-A-C, wrong event, closed/missing/single groups, unchanged jobs and links (host SQLite; no Android instrumentation)')
