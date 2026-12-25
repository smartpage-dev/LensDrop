from pathlib import Path
p=Path('app/src/main/java/app/lensdrop/transfer')
r=lambda n:(p/(n+'.java')).read_text()
t=r('TicketTransport');g=r('TicketProfileGate481');d=r('TicketDesignerActivity');i=r('UsbInlineTicket');a=r('TicketActivity');u=r('usb/UsbDeskActivity');c=r('CloudApi');l=r('TicketLedger');pacing=r('TicketWirePacing');report=r('TicketPrintReport48');q=r('TransferQueueOverview')
checks={
 'profile promotion operator-only, bounded to renderer geometry':all(x in g for x in ['REQUIRED=20','count(c,k)<REQUIRED','s.raster.maxBlackRow<=pattern.maxBlackRow','s.raster.coverage()<=pattern.coverage()','l.size','l.aspect','l.rowBalanced','l.gentle','printer']),
 'diagnostic streak resets on pending attempt and failed observation':all(x in g for x in ['-pending','putString(k+"-count","0")','pass?Math.min(REQUIRED,a.prior+1):0']),
 'only actual sent diagnostics allow paper observation':'if(!sent||!bound(printer))' in d and 'Complete + QR matches' in d,
 'guest profile selected before pinned confirmation and checked again':all('TicketProfileGate481.selected' in x and 'prepared.profile' in x for x in [i,a]),
 'profile immutable in ledger and explicit reprint': 'immutable_ticket_wire_profile' in l and 'profile.equals(old.optString("wire_profile"))' in l,
 'per-write context guard and attempt before write':'!authorized.getAsBoolean()' in t and 'mark.attempted();' in pacing and 'stats.bytes=at' in pacing,
 'no guest send cancellation on temporary pause; thermal and destroy cancellation retained':'!confirmedSend' in a and 'onPause(){foreground=false;cancelGroupSwitch(null);trace' in u and 'inlineGuest.pause()' not in u[u.index('void onPause()'):u.index('void onTrimMemory(')] and 'inlineGuest.close()' in u and 'thermalDecision().media!=UsbThermalPolicy.Reason.NONE)inlineGuest.pause()' in u,
 'paper not inferred from bytes':'Paper unconfirmed' in t and 'sent_unconfirmed' in i and 'outcome_unknown' in i,
 'report has no guest URL or raw photo':'raster_sha256' in report and 'bytes_handed_to_link' in report and 's.url' not in report and 's.id' not in report,
 'uncertain session cannot automatically rearm':'failed&&!uncertainCompletion&&detached' in u and 'CAMERA_NULL_RECHECK' in u,
 'rate is scoped and excludes unknown bytes':'usbKnownRemaining' in q and 'excludes waiting' in r('TransferSpeed481'),
 'network telemetry keeps VPN routing':'waiting_for_vpn_internet' in c and 'active.openConnection(url)' in c and 'TicketOverlap481.GENERATION' in c,
 'single and group status-only refresh retains views':'singleState481.setText' in u and 'if(same){for' in u and 'stableLabels481' in r('usb/UsbLocalGallerySection')
}
for k,v in checks.items():assert v,k;print('PASS',k)
print('PASS',len(checks),'Beta481 source contracts, not Android instrumentation')
