from pathlib import Path
p=Path("app/src/main/java/app/lensdrop/transfer")
t=(p/"TicketLedger.java").read_text();i=(p/"UsbInlineTicket.java").read_text();a=(p/"TicketActivity.java").read_text();u=(p/"UploadEngine.java").read_text();g=(p/"SavedTransferCoordinator.java").read_text();d=(p/"usb/UsbDiagnostics.java").read_text()
checks={
 "Provisional aliases after exact guest URL validation": "groupLocalAlias(g,label)" in t and "singleLocalAlias(job,token,official,label)" in t and "!url.equals(TicketProtocol.guestUrl" in t,
 "Inline ticket preserves pinned confirmation and separate print lane": all(x in i for x in ["ledger.create(scope,id,delivery,label,url,printer,null,prepared.profile.name())","TicketTransport.BUSY.compareAndSet(false,true)","op.send(prepared.packet())"]) and "TransferLane" not in i and "uploadEnabled" not in i,
 "Both ticket routes use shared strict ledger": "ledger.create(scope,id,delivery,label,url,printer,parent,prepared.profile.name())" in a,
 "USB yields not converted to transfer failures": "if(usbGuard!=null){checkUsb();return;}" in u and u.count("checkTransferGate();")==2 and "checkUsb();r=api.chunk" in u and 'catch(MediaWorkGuard.Deferred e){queue.state(j.id,"retry",null,j.attempts,0);' in u,
 "USB upload outcome trace after durable receipt": "queue.update(j.id,update);autoTrace(Flow.AUTO_UPLOAD_RECEIPT" in u and "Flow.AUTO_UPLOAD_DEFERRED" in u and "Flow.AUTO_UPLOAD_RETRY" in u,
 "Worker trace distinguishes dispatch and deferral": "Flow.AUTO_MEDIA_START" in g and "Flow.AUTO_MEDIA_END" in g and "Flow.AUTO_MEDIA_DEFERRED" in g,
 "Both printing routes trace transport stages": all(x in i and x in a for x in ["Flow.TICKET_LEDGER_SAVED","Flow.TICKET_CONNECT","Flow.TICKET_CONNECTED","Flow.TICKET_WRITE","Flow.TICKET_SENT","Flow.TICKET_UNKNOWN"]),
 "Bounded fixed-schema trace": "public enum Flow" in d and "d.record(UsbDiagnosticTrace.Kind.valueOf(event.name()),a,b)" in d,
}
for k,v in checks.items():
 assert v,k
 print("PASS",k)
print("PASS",len(checks),"ticket overlap source contracts; not device tests")
