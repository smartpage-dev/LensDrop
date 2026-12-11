from pathlib import Path
p=Path('app/src/main/java/app/lensdrop/transfer')
s=(p/'usb/UsbDeskActivity.java').read_text();m=(p/'MainActivity.java').read_text();u=(p/'UploadEngine.java').read_text();a=(p/'UsbAutomaticGuest.java').read_text();q=(p/'QueueDb.java').read_text();l=(p/'UsbAutoLedger.java').read_text();w=(p/'WatchLedger.java').read_text();c=(p/'SingleSync.java').read_text();d=(p/'DeliveryCoordinator.java').read_text()
checks={
 'USB source owner on both QR pages':all(x in m for x in ('UsbDeskActivity.class).putExtra("delivery_mode","single")','UsbDeskActivity.class).putExtra("delivery_mode","group")')),
 'Auto enabled by default, independent manual pause': 'uploadEnabled=prefs.getBoolean(uploadKey(),integrated())' in s and 'autoNew=integrated()||' in s,
 'Capture records guest target before shared admission': 'st.commit(sessionId,"USB",item.name,copy.saved,copy.structure,snap,auto,target)' in s and 'admitAutomatic(capture)' in s,
 'Manual admission rejects auto captures': 'if(!c.autoDelivery.isEmpty())return false' in (p/'usb/BetaUploadStore.java').read_text(),
 'Early token persisted with source identity': 'v.put("early_token",InstantQr.token())' in l and 'v.put("delivery_id",delivery)' in l,
 'Optimized asset readiness pinned before preissue': 'usb_preparing' in l and 'AND early_registered=0 AND upload IS NULL' in l,
 'Shared upload engine uses source-specific worker and existing transfer': 'engine.tickUsb' in (p/'SavedTransferCoordinator.java').read_text() and 'queue.dueUsb(boundScope)' in u and 'transfer(job)' in u,
 'USB original never deleted after receipt': 'if(!app.lensdrop.transfer.usb.UsbDeliverySource.isUsb(j.uri)&&file.delete())' in u,
 'Group switch waits for observed backlog': 'canSwitchGroup()' in s and 'synchronized(groupBoundary)' in s and 'observedTargets' in s,
 'History display independent': 'shownGroup=history!=null?history:target' in s and 'usbActive' in w and 'usb_auto_groups' in w,
 'Verification before group assignment': 'SingleSync.verifyUsb' in u and 'early_registered=2' in d and 'r.optString("photo_id")' in c,
 'Early QR uses existing private QR view and ticket engine': 'GuestQrDialog.view(host' in a and 'tickets.confirm(g)' in a,
 'Separate source queues': 'Job dueUsb' in q and "uri NOT LIKE 'lensdrop-usb://capture/%'" in q,
 'Single display hold pins identity': 'held.equals(viewRows.get(i).id)' in s,
 'Group grid three columns': 'if(i%3==0)' in s,
}
for k,v in checks.items():
 assert v,k
 print('PASS',k)
print('PASS',len(checks),'source contracts (not device UI tests)')
