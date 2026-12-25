from pathlib import Path
import re
p=Path("app/src/main/java/app/lensdrop/transfer")
w=(p/"SingleDeliveryActivity.java").read_text();u=(p/"usb/UsbDeskActivity.java").read_text();engine=(p/"UploadEngine.java").read_text()
def section(s,a,b): return s[s.index(a):s.index(b,s.index(a))]
wt=section(w," private void toggleQr()"," private void updateQrVisibility()")
wv=section(w," private void updateQrVisibility()"," private void destroyQr()")
ut=section(u,"    private void toggleSingleQr()","    private void applySingleQrVisibility()")
uv=section(u,"    private void applySingleQrVisibility()","    private void renderSingle(")
ur=section(u,"    private void renderSingle(","    private String tileState")
checks={
 "Missing native IOException import fixed": "import java.io.IOException;" in engine,
 "Watch Folder default hidden": "qrVisible=false" in w and "qrPanel.setVisibility(View.GONE)" in w,
 "Watch Folder QR precedes photo": w.index("qrPanel=LuceUi.card")<w.index("LinearLayout thumb=LuceUi.card")<w.index("summary=LuceUi.label"),
 "Watch Folder toggle replaces full-screen action": 'qrToggle=button(r2,"Show QR",this::toggleQr)' in w and 'qrVisible?"Hide QR":"Show QR"' in wv and 'this::fullQr' not in w,
 "Watch Folder toggle collapses whole card, lazily creates QR and releases when hidden": "qrPanel.setVisibility(View.GONE);destroyQr();return;" in wv and "if(qr==null)" in wv and "qrPanel.setVisibility(View.VISIBLE)" in wv,
 "Watch Folder photo and status updated independent of QR visibility": "loadPhoto(e);}updateQrVisibility();" in w and "summary.setText" in w and "preview.setImageDrawable(null)" in w,
 "Watch Folder QR uses current link on show": "String link=url();if(!link.equals(renderedQr))" in wv and 'renderedQr="";' in w,
 "USB default hidden": "singleQrVisible=false" in u and "singleQrPanel.setVisibility(View.GONE)" in ur,
 "USB QR container before preview": ur.index("grid.addView(singleQrPanel)")<ur.index("grid.addView(im"),
 "USB actual inline toggle": 'singleQr=wide(footer,"Show QR",this::toggleSingleQr)' in u and 'singleQrVisible?"Hide QR":"Show QR"' in u,
 "USB hidden QR takes no space, bigger photo": "singleQrPanel.setVisibility(show?View.VISIBLE:View.GONE)" in uv and "dp(show?180:300)" in uv,
 "USB hidden QR not constructed": "if(show){try" in uv and "inlineGuest.qrView(singleLinkId)" in uv and uv.index("if(show){try")<uv.index("inlineGuest.qrView(singleLinkId)"),
 "USB current photo redraw uses current QR visibility": "applySingleQrVisibility();fillThumbnails(st)" in ur and "singleQrPanel=null;singlePhotoPreview=null;singlePosition=null;" in ur,
 "Visibility only: toggle does not start/stop or modify delivery, upload, hold or selection": all(not re.search(r"\b(?:uploadEnabled|autoNew|singleHold|hold|selected|singleId|activeGroup|pageOffset)\s*=(?!=)|requestStart\(|requestStop\(|admitAutomatic\(|newInlineGroup\(|wakeMedia\(",v) for v in (wt,ut,wv,uv)),
 "Saved instance restores visibility only; fresh entry remains hidden": all('getBoolean("single_qr_visible",false)' in v and 'putBoolean("single_qr_visible",' in v for v in (w,u)),
 "Ticket controls remain separate from visibility": 'ticket_single_job' in w and 'singleTicket=wide(footer,"Print QR",()->singleAction(true))' in u,
}
for k,v in checks.items():
 assert v,k
 print("PASS",k)
print("PASS",len(checks),"single QR source contracts (not native rendering tests)")
