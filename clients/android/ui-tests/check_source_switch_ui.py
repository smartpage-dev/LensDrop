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
# Beta 4.4 shares recovery across explicit legacy and scope-bound USB sessions.
# Verify both inputs to the real predicate, both stop paths, and the start/stop gates.
u=(J/'UsbTransferControl.java').read_text();state=(J/'TransferState.java').read_text()
stop=r[r.index('boolean onStopJob('):];start=r[r.index('boolean onStartJob('):r.index('boolean onStopJob(')]
any_gate='return TransferState.recoveryAllowed(c.active(),requested(c));'
ok('Recovery checks both legacy and bound USB sessions',any_gate in u and 'return legacyActive||usbRequested;' in state and 'TransferState.bound(c.get("scope"),c.get("iv"),c.get("usb_background_scope"),c.get("usb_background_iv"))' in u)
ok('RecoveryJob checks combined gate at start and reschedule','!UsbTransferControl.any(new Config(this))' in start and 'return UsbTransferControl.any(new Config(this));' in stop and 'r.stopped=true' in stop and 'r.engine.stopped=true' in stop)
ok('Stop all disables both recovery inputs','putBoolean("active",false)' in t and 'remove("usb_background_scope")' in t and 'remove("usb_background_iv")' in t and '.commit()' in t and 'RecoveryJob.cancel(context)' in t)
pause=u[u.index('static void pause('):]
ok('Pause disables both inputs and cancels recovery','putBoolean("active",false)' in pause and 'remove("usb_background_scope")' in pause and 'remove("usb_background_iv")' in pause and 'RecoveryJob.cancel(context)' in pause)
ok('Timeout disables both inputs before rescheduling','config.active(false)' in e[e.index('void onTimeout('):e.index('void onDestroy(')] and 'UsbTransferControl.clear(config)' in e[e.index('void onTimeout('):e.index('void onDestroy(')] and 'remove("usb_background_scope").remove("usb_background_iv").commit()' in u)

ok('Android FGS timeout pauses and cancels recovery','config.active(false)' in e[e.index('void onTimeout('):e.index('void onDestroy(')] and 'RecoveryJob.cancel(this)' in e[e.index('void onTimeout('):e.index('void onDestroy(')])
ok('Source change is a separate operator-confirmed action','Switch to selected folder (preserve old queue)' in m and 'Switch watch folder without losing queue?' in m)
ok('Source history never removed when changing folder','CREATE TABLE IF NOT EXISTS source_history' in q and 'DELETE FROM source_history' not in q)
ok('Old QR and queued job records are not re-keyed','void rotateSource(' in q and 'UPDATE watch_sessions SET folder=' in q and 'UPDATE jobs SET' not in q[q.index('void rotateSource('):q.index('String[] pendingSourceSwitch(')])
ok('Watch baseline excludes new folder without deleting historical rows','DELETE FROM watch_items WHERE scope=?' not in w[w.index('void begin('):w.index('void exclude(')])
ok('Active group auto-assign reset on folder change','auto_assign=0,active_group=NULL' in q)
ok('Android queue schema11 migration present','null,11)' in q and 'if(oldVersion<11)createH513(db)' in q)
ok('Stop receiver not exported',any(el.attrib.get('{http://schemas.android.com/apk/res/android}name')=='.TransferStopReceiver' and el.attrib.get('{http://schemas.android.com/apk/res/android}exported')=='false' for el in ET.parse(A/'app/src/main/AndroidManifest.xml').getroot().find('application').findall('receiver')))
print('SOURCE STOP/ROTATION CONTRACT:',len(checks),'checks; NOT a native Android build or hardware test')
