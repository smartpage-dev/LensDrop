from pathlib import Path
import sqlite3,re
p=Path('app/src/main/java/app/lensdrop/transfer')
r=lambda n:(p/(n+'.java')).read_text()
s=r('SavedTransferCoordinator');u=r('usb/UsbDeskActivity');d=r('TicketDesigner48');report=r('TicketPrintReport48');m=r('MainActivity');g=r('TicketProfileGate481');engine=r('UploadEngine');trace=r('usb/UsbDiagnostics')
checks={
 'Actual composer preview and printer share middle rows': 'snapshot.middle' in r('TicketPreview48') and 'if(cfg.cinema)text(out,middle)' in r('TicketPacket48'),
 'Preset retains both low-resolution and full width reference options': 'cinemaPreset(false)' in d and 'cinemaPreset(true)' in d and 'GameBoyPhoto48.Size.RETRO_MINI' in d and 'GameBoyPhoto48.Size.FULL_WIDTH' in d,
 'Layout qualification separate from existing classic': 'l.cinema?"|CINEMA":""' in g,
 'New print history bounded and guest fingerprints removed': 'Math.min(19,before.length())' in report and 'Math.min(20,source.length())' in report and 'if(!s.diagnostic)entry.remove("raster_sha256")' in report and 'ticket_raster_history' in m,
 'No repeated automatic network traces during global cooldown': 'if(System.currentTimeMillis()<config.prefs.getLong("cooldown",0))return false' in s and 'if(!pending())return false;long start' in s,
 'Wake on newly committed capture and manual retry': 'SavedMediaWake49.changed()' in u and 'CAPTURE_COMMITTED,capture.bytes,capture.policy.mode.ordinal());app.lensdrop.transfer.SavedMediaWake49.changed()' in u and 'SavedMediaWake49.changed()' in r('TransferQueueActivity'),
 'Readiness preflight restricted to opted-in S9 or explicit new conservative Panasonic overlap': 'if(!enabledPreflight)return' in u and '(current.verifiedS9()&&(quick||overlap))||overlapOther' in u and 'otherOverlap&&current.verifiedPanasonicOverlap411()' in u and 'item.same(earlier)' in u and 'AcquisitionOptions.reusePreflight' in u and 'AcquisitionOptions.delay(quick&&current.verifiedS9(),attempt)' in u,
 'Gallery retains same-id/hash/eligibility tile on insert/reorder': 'c.hash.equals(priorCapture.hash)' in u and 'oldEligible.contains(c.id)==eligible.get(i)' in u and 'row.addView(prior,reused)' in u,
 'Network category not raw error exported': 'UsbDiagnostics.retryReason' in engine and 'AUTO_RETRY_REASON' in trace and 'UsbDiagnosticTrace.error(code).ordinal()' in trace,
}
for name,passed in checks.items():assert passed,name;print('PASS',name)
# Exercise the actual scheduler SQL against independent SQLite fixture.
sql=re.search(r'String sql="(SELECT MIN\(due\).*?)";',s).group(1)
c=sqlite3.connect(':memory:');c.execute('CREATE TABLE jobs(scope TEXT,uri TEXT,state TEXT,early_registered INTEGER,next_try INTEGER,early_next INTEGER,delivery_id TEXT,delivery_synced INTEGER,delivery_next INTEGER)')
rows=[('s','lensdrop-usb://capture/a','retry',1,30000,0,None,0,0),('s','lensdrop-usb://capture/b','uploaded',1,0,42000,None,0,0),('s','lensdrop-usb://capture/c','uploaded',2,0,0,'g',0,50000),('other','lensdrop-usb://capture/d','queued',1,0,0,None,0,0),('s','content://x','queued',1,0,0,None,0,0),('s','lensdrop-usb://capture/e','retired_local',0,0,0,None,0,0),('s','lensdrop-usb://capture/f','usb_preparing',0,0,0,None,0,0)]
c.executemany('INSERT INTO jobs VALUES(?,?,?,?,?,?,?,?,?)',rows)
def due():return c.execute(sql,('s','s','s')).fetchone()[0]
assert due()==30000
c.execute("DELETE FROM jobs WHERE uri='lensdrop-usb://capture/a'");assert due()==42000
c.execute("DELETE FROM jobs WHERE uri='lensdrop-usb://capture/b'");assert due()==50000
c.execute("UPDATE jobs SET delivery_synced=1 WHERE delivery_id='g'");assert due() is None
print('PASS scheduler SQL 4 deadline/scope cases; no native timing or hardware claim')
