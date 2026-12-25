from pathlib import Path
p=Path('app/src/main/java/app/lensdrop/transfer/usb')
s=(p/'UsbDeskActivity.java').read_text(); d=(p/'DirectPtpSession.java').read_text(); a=(p/'AutoIntake.java').read_text(); diag=(p/'UsbDiagnostics.java').read_text()
checks={
 'Panasonic discovery not fixed PID': 'DirectPtpSession.isCandidate(d)' in s and 'UsbCameraCompatibility.discover' in d,
 'diagnostic is separate from acquisition': 'if(compatibilityTest){launchCompatibilityTest(d);return;}' in s and 'connection.open(log,true)' in s,
 'test owns USB and media exclusion': 'if(!claimLocal())' in s and 'connection.close(log)' in s,
 'diagnostic never creates a capture or guest QR': all(x not in s.split('private void launchCompatibilityTest(',1)[1].split('private void launch(',1)[0] for x in ['st.commit','watchAutomatic','newGroup','UsbTransferControl.resume','admitAutomatic']),
 'S1IIE uses same gate as S5IIX': 'connection.open(log,false)' in s and 'experimentalCameras' not in s and 'allowExperimental' not in d and 'optIn' not in (p/'UsbCameraCompatibility.java').read_text(),
 'S1II conservative only': 'case "DC-S1M2":return pid==S9_PID?Profile.S1II:Profile.UNRECOGNIZED' in (p/'UsbCameraCompatibility.java').read_text() and 'boolean verifiedS9(){return profile==UsbCameraCompatibility.Profile.S9;}' in d and 'boolean verifiedPanasonicOverlap411(){return profile==UsbCameraCompatibility.Profile.S5IIX||profile==UsbCameraCompatibility.Profile.S1IIE;}' in d,
 'capability errors distinguished': 'UsbCameraCompatibility.CapabilityRejection' in d and 'UsbCameraCompatibility.failureCategory(failure)' in s,
 'optional storage metadata response recorded without replacing IDs': 'UsbCameraCompatibility.storageInfoIssue(sr.code,sr.data==null?0:sr.data.length)' in d and 'stores=r.ok()?PtpWire.ids(r.data):null' in d,
 'no force claim': 'connection.claimInterface(face,false)' in d and 'claimInterface(face,true)' not in d,
 'no automatic unknown profile': 'profile==UsbCameraCompatibility.Profile.UNRECOGNIZED' in d,
 'C108 semantics unchanged': 'e.code==0xc108&&seen.record(e)' in d and 'e.code!=0xc108' in a,
 'non-S9 auto reconnect disabled': 'connection.verifiedS9()' in s and 'reconnect&&!drain' in s,
 'non-S9 conservative readiness': 'quick&&current.verifiedS9()' in s,
 'report present in normal diagnostics': 'last_camera_compatibility_report' in diag and '-camera-compat-report' in s,
 'no serial or device name in discovery report': all(x not in d.split('static String discoveryReport(',1)[1].split('static DirectPtpSession connect(',1)[0] for x in ['getSerialNumber','getDeviceName','getDeviceId']),
}
for k,v in checks.items():
    assert v,k
    print('PASS',k)
print('PASS',len(checks),'source contracts (not Android hardware verification)')
