from pathlib import Path
p=Path('app/src/main/java/app/lensdrop/transfer/usb')
s=(p/'UsbDeskActivity.java').read_text();d=(p/'UsbDiagnostics.java').read_text();w=(p/'UsbSavedWork.java').read_text()
section=lambda a,b:s[s.index(a):s.index(b,s.index(a))]
poll=section('private void poll(){','private void tickMedia()')
window=section('private boolean thumbnailWindow(){','private boolean detailPreviewWindow()')
fill=section('private void fillThumbnails(','private void thumbnail(')
checks={
 'saved camera event refreshes local display': 'if(saved)refreshLocalPreview(true)' in s,
 'periodic refresh no camera backlog dependency': 'refreshLocalPreview(false)' in poll and 'pending<=1' not in poll,
 'lightweight decode independent of capture and upload ownership': all(x not in window for x in ('pending','MEDIA_OWNER','acquiring','mediaWindow')),
 'thermal and memory limits retained': 'thermalDecision().thumbnails' in window and 'UsbPreviewPolicy.decodeAllowed(m.lowMemory' in window,
 'cached previews displayed before decode guard': fill.index('bindPreview(iv,e.getValue(),cached,true,-1)')<fill.index('if(!thumbnailWindow())return'),
 'bounded local work': 'UsbPreviewPolicy.MAX_PENDING' in fill and 'new ThreadPoolExecutor(1,1' in s and 'thumbRetryAt' in fill,
 'reads committed original, not remote': 'decode(st.original(c),singleMode()?720:200)' in s,
 'refill after decode and lifecycle cancellation': 'ui.postDelayed(thumbRefill,UsbPreviewPolicy.REFILL_MS)' in s and s.count('ui.removeCallbacks(thumbRefill)')>=3,
 'heavy media guard unchanged': 'UsbDeskActivity.savedMediaWindow(scope)' in w and '!MEDIA_OWNER.get()' in section('private boolean detailPreviewWindow()','private void fillThumbnails('),
 'privacy-safe local preview timing': 'LOCAL_PREVIEW_READY' in s and 'LOCAL_PREVIEW_READY' in d and 'LOCAL_PREVIEW_FAILED' in d,
 'retained display scope and capture identity': 'sameScope()' in fill and 'e.getValue().hash.equals(c.hash)' in s,
}
for k,v in checks.items():
 assert v,k
 print('PASS',k)
print('PASS',len(checks),'local preview source contracts; not native UI tests')
