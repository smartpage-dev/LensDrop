from pathlib import Path
p=Path('app/src/main/java/app/lensdrop/transfer')
r=lambda n:(p/(n+'.java')).read_text()
u=r('usb/UsbDeskActivity');d=r('usb/DirectPtpSession');w=r('usb/UsbSavedWork');e=r('UploadEngine');s=r('SingleSync');t=r('usb/UsbDiagnostics')
checks={
 'commits set dirty and schedule even within prior refresh interval': 'if(saved){commitDirty=true;scheduleGalleryWake();}' in u,
 'no lost refresh while reader busy': 'if(!reading.compareAndSet(false,true)){galleryDirty=true;return;}' in u and 'finally{ui.post(()->{reading.set(false);scheduleGalleryWake();});}' in u,
 'single delayed refresh callback and lifecycle cancellation': 'ui.removeCallbacks(galleryWake);long delay=' in u and u.count('ui.removeCallbacks(galleryWake)')>=4 and 'ui.post(tick);scheduleGalleryWake();' in u,
 'warm guard and bounded preview worker': 'thermalDecision().thumbnails,true' in u and 'new ArrayBlockingQueue<>(8)' in u and 'UsbPreviewPolicy.MAX_PENDING' in u,
 'finish and leave is explicit; background is still unsafe': 'setPositiveButton("Finish & leave"' in u and 'if(leave&&normal&&foreground&&sameScope()&&!ticketSending())finish()' in u and 'dead||abort||!foreground||!sameScope()' in u,
 'requires confirmed PTP close and released interface': 'normal=!failed&&closeOk&&!abort' in u and 'released&&connection!=null&&connection.closeConfirmed()' in u and 'closeConfirmed=r.ok()' in d and 'if(!connection.releaseInterface(face))closeConfirmed=false' in d,
 'existing quiet drain and uncertainty retained': 'schedule.quiet(now,intake.hasPending())' in d and 'reader.quiesce()' in d and 'CAMERA_DRAIN_BACKGROUND' in u and 'CAMERA_CLOSE_UNCONFIRMED' in u,
 'image settings scoped and applied only on next run': 'prefKey+"-image-"+(integrated()?deliveryMode:"manual")' in u and 'if(!sameScope())return;String key=imageSettingsKey()' in u and 'final BetaOutputPolicy snap=runPolicy' in u,
 'newer navigation is independent of receiving group': 'navigateSingle(-1)' in u and 'UsbPreviewPolicy.offset(pageOffset,older)' in u and 'shownGroup=history!=null?history:target' in u,
 'derivative pinned only through verified asset with original guards': 'prepare(st,c,session);outputCheck(session);if(out.outputReady(c))' in w and 'out.asset(c,()->outputCheck(session));ledger.ready(c.id,a.bytes,a.hash);trace(UsbDiagnosticTrace.Kind.OUTPUT_READY_ADMITTED' in w,
 'per capture trace uses same opaque alias, not raw capture ID': 'PreviewIdentity491.token(scope,capture)' in t and 'flow(c,scope,event,alias,value)' in t and 'AUTO_CAPTURE_RECEIPT,j.id,captureAge(j.modified)' in e,
 'QR verification trace follows existing exact response check and ledger update': s.index('q.update(id,v);\n            if(verified&&onVerified!=null)')>s.index('r.optString("photo_id")') and 'AUTO_CAPTURE_QR_VERIFIED,id,captureAge(created)' in e,
 'mandatory preissue and receipt verification retained': 'SingleSync.verifyUsb(queue,boundScope' in e and 'SingleSync.one(queue,boundScope' in e and 'DeliveryCoordinator.syncAssignments' in e,
}
for k,v in checks.items(): assert v,k;print('PASS',k)
print('PASS',len(checks),'Beta410 source contracts (not native instrumentation)')
