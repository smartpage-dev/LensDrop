#!/usr/bin/env python3
"""Source-level invariants only; real Android service/device behavior needs field validation."""
from pathlib import Path
import xml.etree.ElementTree as ET
A=Path(__file__).resolve().parents[1]
J=A/'app/src/main/java/app/lensdrop/transfer'
checks=[]
def ok(title,condition):
 assert condition,title
 checks.append(title);print('PASS',title)
m=(J/'MainActivity.java').read_text();q=(J/'QueueDb.java').read_text();w=(J/'WatchLedger.java').read_text();e=(J/'EventService.java').read_text();p=(J/'PrintService.java').read_text();r=(J/'RecoveryJob.java').read_text();t=(J/'TransferControls.java').read_text();s=(J/'TransferStopReceiver.java').read_text()
ok('Explicit stop all and stop-close controls exist in Event', 'Stop ALL background transfers' in m and 'Stop transfers and close LensDrop' in m)
ok('Stop all preserves queued work (no SQLite mutation)', 'putBoolean("active",false)' in t and 'putBoolean("print_active",false)' in t and 'stopService(new Intent(context,EventService.class))' in t and 'stopService(new Intent(context,PrintService.class))' in t and 'delete' not in t)
ok('Periodic recovery cancellation in stop all','RecoveryJob.cancel(context)' in t)
ok('Stop notification action belongs to non-exported receiver','TransferStopReceiver.class' in e and 'TransferStopReceiver.class' in p and 'TransferControls.stopAll(context)' in s)
ok('Event service removes foreground notification on destroy','stopForeground(STOP_FOREGROUND_REMOVE);' in e)
ok('Print service removes foreground notification on destroy','stopForeground(STOP_FOREGROUND_REMOVE);' in p)
ok('RecoveryJob will not reschedule after user stop','return new Config(this).active()' in r)
ok('Android FGS timeout pauses and cancels recovery','config.active(false)' in e[e.index('void onTimeout('):e.index('void onDestroy(')] and 'RecoveryJob.cancel(this)' in e[e.index('void onTimeout('):e.index('void onDestroy(')])
ok('Source change is a separate operator-confirmed action','Switch to selected folder (preserve old queue)' in m and 'Switch watch folder without losing queue?' in m)
ok('Source history never removed when changing folder','CREATE TABLE IF NOT EXISTS source_history' in q and 'DELETE FROM source_history' not in q)
ok('Old QR and queued job records are not re-keyed','void rotateSource(' in q and 'UPDATE watch_sessions SET folder=' in q and 'UPDATE jobs SET' not in q[q.index('void rotateSource('):q.index('String[] pendingSourceSwitch(')])
ok('Watch baseline excludes new folder without deleting historical rows','DELETE FROM watch_items WHERE scope=?' not in w[w.index('void begin('):w.index('void exclude(')])
ok('Active group auto-assign reset on folder change','auto_assign=0,active_group=NULL' in q)
ok('Android queue schema11 migration present','null,11)' in q and 'if(oldVersion<11)createH513(db)' in q)
ok('Stop receiver not exported',any(el.attrib.get('{http://schemas.android.com/apk/res/android}name')=='.TransferStopReceiver' and el.attrib.get('{http://schemas.android.com/apk/res/android}exported')=='false' for el in ET.parse(A/'app/src/main/AndroidManifest.xml').getroot().find('application').findall('receiver')))
print('SOURCE STOP/ROTATION CONTRACT:',len(checks),'checks; NOT a native Android build or hardware test')
