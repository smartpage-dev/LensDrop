from pathlib import Path
p=Path('app/src/main/java/app/lensdrop/transfer')
m=(p/'MainActivity.java').read_text();s=(p/'usb/UsbDeskActivity.java').read_text();g=(p/'UsbInlineGuest.java').read_text();t=(p/'UsbInlineTicket.java').read_text();j=(p/'UsbGuestJournal.java').read_text()
checks={
 'Both QR entries launch the USB session owner in different modes': all(x in m for x in ('UsbDeskActivity.class).putExtra("delivery_mode","single")','UsbDeskActivity.class).putExtra("delivery_mode","group")')),
 'Single uses fixed navigation and USB start, with large selected preview': all(x in s for x in ('wide(nav,"Previous"','wide(nav,"Latest"','singleHoldButton=wide','Start USB Direct','renderSingle(s,page,states,viewTotal)','count=1')),
 'Single selection clears the old QR before navigating': 'singleId="";singleLinkId=null;destroyInlineQr();grid.removeAllViews()' in s,
 'Hold preserves identity, not list position': 'held.equals(viewRows.get(i).id)' in s,
 'Group remains three-column and historical display does not redirect receiving target': 'if(i%3==0)' in s and 'shownGroup=history!=null?history:target' in s and 'displayedGroup==null' in s,
 'New group blocks add until creation confirmed': '!groupDraftPending&&displayedGroup==null' in s and 'inlineGuest.draft()!=null' in s,
 'Group confirmation pins a named target before cloud upload': 'targetName=inlineGuest.linkLabel(target)' in s and s.index('inlineGuest.requestGroup(c.id,guestTarget)')<s.index('if(out.admit(c))'),
 'Ordinary upload explicitly enables dispatch, no Queue only choice': '"Upload now"' in s and '"Queue only"' not in s and 'controlEpoch==uploadControlEpoch' in s and '!settled.isEmpty()' in s,
 'Actual pause reasons distinguished': all(x in s for x in ('PAUSED / resume from queue','Waiting for camera / quiet window','Waiting for network retry','Image preparation paused')),
 'Guest processing runs in same media lane with camera guard': 'inlineGuest.processOne(receipts,this::mediaGuard)' in s and 'guard(gate)' in g and 'TransferLane.enter()' in g,
 'Guest target persists and is verified against receipt before confirmation': 'journal.pin(photo,target)' in g and 'journal.confirmCaptureGroup(capture,target)' in g and 'UsbGuestRules.pinned(captureGroup(id),group)' in j,
 'Inline guest path uses same-host dialogs, never opens another Activity for QR/ticket': 'GuestQrDialog.show(host' in g and 'tickets.confirm(g)' in g and 'startActivity' not in g and 'startActivity' not in t,
 'Ticket ledger records immutable intent, no automatic resend': all(x in t for x in ('ledger.create(scope,id,delivery,label,url,printer,null,prepared.profile.name())','ledger.claim(scope,id)','sent_unconfirmed','outcome_unknown','TicketTransport.BUSY.compareAndSet')),
 'Ticket stops on thermal restriction or destruction; temporary pause is allowed': 'inlineGuest.pause();' in s and 'thermalDecision().media!=UsbThermalPolicy.Reason.NONE' in s and 'op.cancel()' in t and 'sendBound(printer)' in t and 'inlineGuest.close()' in s,
 'Legacy group receiver not mutated by new guest code': 'WatchLedger' not in g and '/publish' not in g and '/release' not in g,
 'New diagnostic summary exposes no identity values': 'put("live_pending_delivery_intents",pendingLiveRequests().size())' in j,
}
for k,v in checks.items():
 assert v,k
 print('PASS',k)
print('PASS',len(checks),'Beta 4.1 source contracts (not native UI instrumentation)')
