from pathlib import Path
p=Path('app/src/main/java/app/lensdrop/transfer')
r=lambda n:(p/(n+'.java')).read_text()
i=r('UsbInlineTicket');a=r('TicketArtwork');t=r('TicketTransport');u=r('usb/UsbDeskActivity');d=r('usb/DirectPtpSession');report=r('TicketPrintReport48');source=r('usb/UsbDeliverySource')
probe=i[i.index('void preparePrinter()'):i.index('private boolean retryRow')]
checks={
 'No-print probe has no packet or ledger call': 'op.connect(' in probe and 'op.close()' in probe and 'op.send(' not in probe and 'TicketLedger' not in probe and 'TicketTransport.BUSY.compareAndSet' in probe,
 'Inline retry only explicit after persisted zero-write failure': 'TicketConnection491.retryAllowed(claimed,recorded,op.writeAttempted(),op.stats.bytes,op.connectReason)' in i and 'Confirm ONE retry' in i and 'retryRow(q,retry)' in i and 'ledger.create(scope,id,delivery,label,url,printer,retry.id,prepared.profile.name())' in i,
 'Retry pinned source and original URL, new attempt id': 'f.prepared.recheck(q,scope,f.delivery,f.url)' in i and 'f.prepared.reissue(scope,next,config)' in i and 'snapshot.delivery,snapshot.label,snapshot.url,eventName,snapshot.layout,snapshot.raster' in a and 'UUID.randomUUID()' in i,
 'Freshly verified original before raster cache lookup': a.index('UsbDeliverySource.verifiedTicketAsset')<a.index('CACHE.get(key)') and 'CopyVerifier.rawHash(f,c.bytes).equals(c.hash)' in source and 'private TicketAsset(' in source and 'asset.decode(256)' in a,
 'Mutable watch source still verified and never cached': 'CopyVerifier.rawHash(f,s.size)' in a and 'else{b=localPhoto(c,scope,s,safe)' in a and 'if(key!=null&&safe.getAsBoolean())CACHE.put' in a,
 'Fixed error classification, deadline and no automatic retry': 'connectTimedOut.set(true);cancel();' in t and 'connectReason.name()' in report and 'connect_stage' in report and 'op.writeAttempted()' in report,
 'Conservative overlap explicit model opt-ins, unchanged 2s and metadata rechecks': 'runOverlapReadiness&&!runFast' in u and 'AcquisitionOptions.reusePreflight(current.verifiedS9()||current.verifiedPanasonicOverlap411(),enabledPreflight,attempt' in u and '(overlap&&current.verifiedS9()||overlapOther)&&reused' in u and 'overlapConservative&&(!(verifiedS9()||verifiedPanasonicOverlap411())||delayMs!=AcquisitionOptions.CONSERVATIVE_MS' in d and 'before=object(item.handle,log)' in d and 'if(!item.same(before))' in d and 'if(!item.same(object(item.handle,log)))' in d,
 'Preview aliases, ages and decode times not raw capture IDs': 'PreviewIdentity491.token(scope,capture.id)' in u and 'LOCAL_PREVIEW_FIRST:UsbDiagnosticTrace.Kind.LOCAL_PREVIEW_REVISIT,token,age' in u and 'LOCAL_PREVIEW_DECODE_MS,token,decodeMs' in u and 'HmacSHA256' in r('usb/PreviewIdentity491'),
 'Bitmap budget and pressure trim, no recycling displayed cached bitmaps': 'LruCache<String,Bitmap>(8*1024*1024)' in u and 'onTrimMemory(int level)' in u and 'thumbCache.evictAll()' in u and 'Bitmap.Config.RGB_565' in r('TicketBitmap48'),
 'Scoped diagnostics history excludes guest raster fingerprints': 'if(s.diagnostic&&s.raster!=null)' in report and 'if(!report.optBoolean("diagnostic"))report.remove("raster_sha256")' in report and 'ticket_connection_probe_last' in r('MainActivity'),
}
for k,v in checks.items():assert v,k;print('PASS',k)
print('PASS',len(checks),'Beta491 source contracts (not native instrumentation)')
