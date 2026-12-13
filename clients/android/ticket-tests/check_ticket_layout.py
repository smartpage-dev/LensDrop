from pathlib import Path
p=Path('app/src/main/java/app/lensdrop/transfer')
a=(p/'TicketActivity.java').read_text();i=(p/'UsbInlineTicket.java').read_text();l=(p/'TicketArtwork.java').read_text();q=(p/'TicketPhotoSelection.java').read_text();d=(p/'TicketDesignerActivity.java').read_text();s=(p/'usb/UsbDeliverySource.java').read_text();t=(p/'TicketTransport.java').read_text();m=(p/'MainActivity.java').read_text();manifest=Path('app/src/main/AndroidManifest.xml').read_text()
checks={
 'Designer accessible and private activity':'TicketDesignerActivity.class' in a and 'TicketDesignerActivity.class' in m and 'android:name=".TicketDesignerActivity" android:exported="false"' in manifest,
 'Event-specific settings and explicit save':'key(scope,"v1")' in l and 'key(scope,"v2")' in l and 'scope.equals(c.get("scope"))' in l and 'TicketArtwork.save' in d,
 'Designer prints only synthetic test, no guest QR or guest ledger':all(x not in d for x in ['GuestQrDialog','TicketLedger','.packet(']) and 's.diagnostic' in d and 's.id!=null' in d and 's.delivery!=null' in d and 'TicketPacket48.TEST_URL.equals(s.url)' in d and 'op.send(s.bytes())' in d,
 'Both ticket paths pin preview packet':all('TicketArtwork.prepare' in x and 'prepared.packet()' in x and 'TicketArtwork.confirmView' in x and 'prepared.recheck' in x for x in [a,i]),
 'Photo selection exact scoped Single QR or group':'scope=? AND is_test=0' in q and 'COALESCE(single_path' in q and 'delivery_id=?' in q and 'selection.same(TicketPhotoSelection.find(' in l,
 'Verified USB original and Watch Folder byte hash':'CopyVerifier.rawHash(f,c.bytes).equals(c.hash)' in s and 'CopyVerifier.rawHash(f,s.size)' in l and 'WATCH_LIMIT' in l,
 'No cloud photo fallback':'CloudApi.sha' in l and 'new CloudApi(' not in l and 'Photo unavailable or not yet verified' in l,
 'Transport bounded and remains explicit':'packet.length>TicketPacket48.MAX_PACKET' in t and 'writeAttempted=true' in t and 'TicketTransport.BUSY.compareAndSet' in a and 'TicketTransport.BUSY.compareAndSet' in i,
 'Sample QR cannot grant live guest access': 'non-live demo link' in d and 'https://example.invalid/p/00000000000000000000000000000000' in (p/'TicketDesigner48.java').read_text() and 'TicketPreview48.view(host,s,true)' in (p/'TicketDesigner48.java').read_text() and 'DEMO / NOT A LIVE TICKET' in (p/'TicketPreview48.java').read_text(),
 'No upload control in ticket art':'TransferLane' not in l and 'TransferLane' not in i,
}
for k,v in checks.items():assert v,k;print('PASS',k)
print('PASS',len(checks),'ticket designer source contracts; not native tests')
