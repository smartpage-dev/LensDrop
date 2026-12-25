from pathlib import Path
p=Path('app/src/main/java/app/lensdrop/transfer')
a=(p/'TicketArtwork.java').read_text();d=(p/'TicketDesignerActivity.java').read_text();ui=(p/'TicketDesigner48.java').read_text();t=(p/'TicketTransport.java').read_text();report=(p/'TicketPrintReport48.java').read_text();m=(p/'MainActivity.java').read_text();q=(p/'TicketPacket48.java').read_text();paths=[(p/n).read_text() for n in ['TicketActivity.java','UsbInlineTicket.java']]
checks={
 'Legacy preference namespace retained, new save additive':'key(scope,"v1")' in a and 'TicketLayoutMigration48.from' in a and 'key(scope,"v2")' in a and '.remove(' not in a,
 'Scope checked at save and prepare':'scope.equals(c.get("scope"))' in a and 'scope.equals(config.get("scope"))' in a,
 'Verified source unchanged':'CopyVerifier.rawHash(f,s.size)' in a and 'UsbDeliverySource.verifiedTicketAsset' in a and 'selection.same(TicketPhotoSelection.find(' in a,
 'Production renderer and exact pinned preview':'TicketBitmap48.render(b,l)' in a and 'TicketPreview48.view(a,p.snapshot)' in a and 'snapshot.bytes()' in a,
 'Both routes explicitly confirm fallback':all('Print QR ONLY' in s and 'prepared.recheck' in s and 'prepared.packet()' in s for s in paths),
 'Both routes report unconfirmed outcomes':all('TicketPrintReport48.record' in s and 'sent_unconfirmed' in s and 'outcome_unknown' in s for s in paths),
 'Designer callback saves actual scope':'TicketDesigner48.open' in d and 'TicketArtwork.save(config,scope,l)' in d,
 'Diagnostic explicitly confirmed and synthetic':'TicketPacket48.diagnostic(draft())' in ui and 'Print ONE test - no guest link' in ui and 's.id!=null' in d and 's.delivery!=null' in d and 'TicketPacket48.TEST_URL.equals(s.url)' in d,
 'Diagnostic shares busy lock and foreground guard':'TicketTransport.BUSY.compareAndSet(false,true)' in d and 'foreground&&!isFinishing()' in d and 'op.cancel()' in d and 'op.close()' in d and 'BUSY.set(false)' in d,
 'No guest ledger or cloud write in diagnostic host':'TicketLedger' not in d and 'CloudApi' not in d,
 'Maximum packet enforced by transport':'packet.length>TicketPacket48.MAX_PACKET' in t and 'MAX_PACKET=32768' in q,
 'Redacted report included':'ticket_raster_last' in m and 'TicketRasterReport48.summary(s.raster)' in report and 'physical_verified",false' in report and 's.url' not in report and 's.id' not in report,
 'Native QR stays mandatory':'TicketProtocol.nativeQr(url)' in q and 'TicketProtocol.validateUrlForScope(scope,url)' in q,
}
for name,passed in checks.items():assert passed,name;print('PASS',name)
print('PASS',len(checks),'Beta48 integration source checks; native APK not tested')
