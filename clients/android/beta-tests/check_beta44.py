from pathlib import Path
p=Path('app/src/main/java/app/lensdrop/transfer')
r=lambda name:(p/(name+'.java')).read_text()
s=r('usb/UsbDeskActivity');w=r('usb/UsbSavedWork');e=r('EventService');c=r('SavedTransferCoordinator');q=r('TransferQueueActivity');g=r('GalleryActivity');l=r('GalleryLedger');u=r('UploadEngine');a=r('ArchiveStaging');pr=r('PrintActivity')
group=r('usb/GroupSwitch411'); ptp=r('usb/DirectPtpSession')
checks={
 'service dispatch owns both ledgers': 'saved.tick()' in e and 'work.step(guard' in c and 'UsbUploadBridge.send' in w and 'engine.tickUsb(g)' in c,
 'foreground USB does not own transfer engine': 'private void tickMedia(){if(!foreground||dead)return;uploadEnabled=' in s and 'UsbUploadBridge.send' not in s and 'inlineGuest.processOne' not in s,
 'explicit resume bound to scope and credential': 'TransferState.bound' in r('UsbTransferControl') and 'boundScope.equals(config.get("scope"))' in u and 'iv.equals(config.get("iv"))' in c,
 'timeout retains durable jobs and requires resume': 'onTimeout(int startId,int fgsType)' in e and 'UsbTransferControl.clear(config)' in e and 'RecoveryJob.cancel(this)' in e,
 'manual local-only cannot be dispatched by auto adapter': 'c.autoDelivery.isEmpty()' in w and 'UsbMediaSchedule.next(st,out,manualRows,manual,prep' in w,
 'background preparation uses thermal and storage guards': 'resource(context).media' in w and 'UsbLiveWork.WRITE_RESERVE' in w and 'memory(c)' in w,
 'camera priority remains enforced and group quiet boundary increased': ('UsbDeskActivity.savedMediaWindow(scope)' in w and 'observedTargets.isEmpty()' in s and 'pending==0&&GroupSwitch411.quiet(cameraChangedAt,SystemClock.elapsedRealtime())' in s and 'GroupSwitch411.quiet(last,boundaryNow)' in ptp and 'QUIET_MS=2500' in group and 'now-changed>=QUIET_MS' in group),
 'inline queue preserves capture activity': 'TransferQueueActivity.showInline(a)' in r('UsbTransferControl') and 'Upload Queue' in s and 'showInline(Activity a)' in q,
 'single and group QR routes pinned in gallery': 'ticket_single_job' in g and 'ticket_delivery_id' in g and 'ticket_scope' in g and 'has_single' in l,
 'USB originals first and bounded retry': 'UsbDeliverySource.thumbnail' in g and 'retryBlanks(scope)' in g and 'getOrDefault(tile.getKey(),0)<3' in g,
 'missing cloud flags unknown': 'visibility_known' in g and '"Unknown"' in g and 'remote.has("gallery_visible")' in g,
 'registration priority and immutable automatic target': 'TransferLane.requestRegistration()' in pr and 'registrationWaiting()' in u and 'Automatic USB guest target is fixed' in a,
 'bounded privacy-safe diagnostic timing': 'Flow.AUTO_REGISTER' in u and 'Flow.AUTO_CHUNK' in u and 'Flow.AUTO_STAGE' in u,
}
for k,v in checks.items():
 assert v,k
 print('PASS',k)
print('PASS',len(checks),'Beta 4.4 source contracts; not Android instrumentation')
