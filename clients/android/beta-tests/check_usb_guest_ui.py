from pathlib import Path
p=Path('app/src/main/java/app/lensdrop/transfer')
s=(p/'UsbGuestActivity.java').read_text();g=(p/'DeliveryActivity.java').read_text();t=(p/'TicketActivity.java').read_text();l=(p/'TicketLedger.java').read_text();pr=(p/'PrintActivity.java').read_text();a=(p/'usb/UsbGuestAccess.java').read_text()
checks={
 'Group grid has fixed three columns': 'if(i%3==0)' in s and 'members.length()%3' in s,
 'Group photo preview has pinned QR and print actions': 'groupAction(target,false)' in s and 'groupAction(target,true)' in s and 'Print this photo' in s,
 'Single screen uses large individual photo and navigation': 'renderSingle()' in s and 'Previous' in s and 'Next' in s and 'Single QR' in s,
 'Existing group screen hides full QR until requested': 'if(groupOnly){qr.setVisibility(View.GONE)' in g and 'pinnedQr(groupId,false)' in g,
 'New activity does not mutate WatchLedger receiver': 'new WatchLedger' not in s and '.resume(scope' not in s,
 'Assignment checks receipt and pins before dispatch': s.index('j.pin(p.cloudId,target)')<s.index('api.call("/v1/device/photos/"+p.cloudId+"/delivery"') and 'j.confirm(p.cloudId,target)' in s,
 'Cloud identity is checked': 'identity.getJSONObject("event").getString("id")' in s and 'identity.getString("device_id")' in s,
 'No USB delivery from local-only rows': 'p.uploaded&&!already.contains' in s and 'if(!p.uploaded)' in s,
 'Selected ticket is pinned to event and delivery': 'ticket_delivery_id' in t and 'scope.equals(pinnedScope)' in t and 'UsbGuestJournal.cached' in l,
 'USB print retains independent explicit asset choice': 'requestedUsbVariant' in pr and 'stagedHash.equals(usbAsset.hash)' in pr and 'String archiveId=null;if(!isUsb){TransferLane.requestRegistration()' in pr and 'archiveId=ArchiveStaging.register' in pr,
 'Print source has no derivative fallback': 's.variant(c,c.policy.print' in a and 'Original not verified' in a,
 'Guest activity does not request gallery/slideshow release': '/publish' not in s and '/release' not in s,
}
for k,v in checks.items():
 assert v,k
 print('PASS',k)
print('PASS',len(checks),'USB guest source contracts (not Android UI instrumentation)')
