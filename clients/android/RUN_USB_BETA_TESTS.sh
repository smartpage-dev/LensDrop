#!/bin/sh
set -eu
cd "$(dirname "$0")"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
U=app/src/main/java/app/lensdrop/transfer/usb
javac --release 17 -d "$OUT" "$U/CopyVerifier.java" "$U/JpegStructure.java" "$U/TiffFields.java" "$U/ExifOrientation.java" "$U/MpfIndex.java" "$U/OutputProfile.java" "$U/OutputStore.java" "$U/CandidateArchive.java" "$U/AutoJournal.java" "$U/RecoveryLedger.java" "$U/BetaOutputPolicy.java" "$U/UsbLiveWork.java" "$U/UsbMediaSchedule.java" "$U/BetaCaptureStore.java" "$U/BetaUploadStore.java" beta-tests/BetaCaptureStoreTest.java beta-tests/BetaUploadStoreTest.java beta-tests/UsbLiveWorkTest.java beta-tests/UsbMediaScheduleTest.java
java -cp "$OUT" app.lensdrop.transfer.usb.BetaCaptureStoreTest
java -cp "$OUT" app.lensdrop.transfer.usb.BetaUploadStoreTest
java -cp "$OUT" app.lensdrop.transfer.usb.UsbLiveWorkTest
java -cp "$OUT" app.lensdrop.transfer.usb.UsbMediaScheduleTest
PROBE=../camera-probe/tests
mkdir -p "$OUT/ref-tests"
for t in CopyVerifierTest PtpWireTest ProbeEnumerationTest DiagnosticTest MpfIndexTest AutoIntakeTest AcquisitionOptionsTest BurstQueueTest InterruptPumpTest OutputProfileTest; do
  sed 's/package app\.lensdrop\.cameraprobe;/package app.lensdrop.transfer.usb;/' "$PROBE/$t.java" > "$OUT/ref-tests/$t.java"
done
javac --release 17 -cp "$OUT" -d "$OUT" "$U/PtpWire.java" "$U/ProbeEnumeration.java" "$U/Quarantine.java" "$U/RepeatHashes.java" "$U/EventGate.java" "$U/GuardThrottle.java" "$U/AutoIntake.java" "$U/AcquisitionOptions.java" "$U/BurstSchedule.java" "$U/InterruptPump.java" "$OUT"/ref-tests/*.java
for t in CopyVerifierTest PtpWireTest ProbeEnumerationTest DiagnosticTest MpfIndexTest AutoIntakeTest AcquisitionOptionsTest BurstQueueTest InterruptPumpTest OutputProfileTest; do
  java -cp "$OUT" "app.lensdrop.transfer.usb.$t"
done

# Camera compatibility policy and source contracts (physical tests still required).
javac --release 17 -cp "$OUT" -d "$OUT" "$U/UsbCameraCompatibility.java" beta-tests/UsbCameraCompatibilityTest.java
java -cp "$OUT" app.lensdrop.transfer.usb.UsbCameraCompatibilityTest
python3 beta-tests/check_camera_compatibility.py
