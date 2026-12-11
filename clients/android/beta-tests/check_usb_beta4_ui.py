from pathlib import Path
p=Path('app/src/main/java/app/lensdrop/transfer')
m=(p/'MainActivity.java').read_text();s=(p/'usb/UsbDeskActivity.java').read_text();g=(p/'UsbGuestActivity.java').read_text();d=(p/'usb/UsbDiagnostics.java').read_text()
checks={
 'Home USB workspace visible before legacy progress': m.index('LinearLayout usbDesk=')<m.index('LinearLayout progress='),
 'Home distinguishes Group and Single': '"USB Group QR · 3-column gallery"' in m and '"USB Single Photo QR"' in m and 'putExtra("delivery_mode","group")' in m and 'putExtra("delivery_mode","single")' in m,
 'USB desk fixed shortcuts outside scrolling body': s.index('LinearLayout guestBar=')<s.index('ScrollView sc='),
 'Desk explicit group and single routes': '()->guestDelivery(false)' in s and '()->guestDelivery(true)' in s and 'putExtra("delivery_mode",single?"single":"group")' in s,
 'No interruption implicit in utility desk navigation': 'if(!foreground||!sameScope()||acquiring||busy||closing||permissionPending||permissionGranted||reconnectPending)' in s,
 'Return reuses existing USB desk': 'Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP' in g,
 'Mode chosen in USB settings persists': 'thermalProfile=button(settingsPanel' in s and 'putString(UsbThermalPolicy.KEY,modes[n].name()).commit()' in s,
 'Start control checks gate': 'start.setEnabled(idle&&cameraAllowed)' in s and s.count('!allowCameraStart()')>=3,
 'Adaptive pacing honored at dispatch and next wake': 'SystemClock.elapsedRealtime()<nextAt' in (p/'usb/UsbSavedWork.java').read_text() and 'Math.max(120,resource(context).gapMs)' in (p/'usb/UsbSavedWork.java').read_text(),
 'Thumbnail uses chosen policy': '&&thermalDecision().thumbnails' in s,
 'Privacy-safe diagnostic reasons': all(x in d for x in ['usb_thermal_profile','usb_thermal_mode_legend','usb_thermal_reason_legend','CAMERA_START_BLOCKED/CAMERA_RESOURCE_STOP']),
 'Legacy mode remains separate': 'USB Direct has its own profile' in m,
}
for k,v in checks.items():
 assert v,k
 print('PASS',k)
print('PASS',len(checks),'Beta 4 source contracts (not Android instrumentation)')
