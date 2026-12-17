#!/bin/sh
set -eu
cd "$(dirname "$0")"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
U=app/src/main/java/app/lensdrop/transfer/usb
javac --release 17 -d "$OUT" "$U/CopyVerifier.java" "$U/JpegStructure.java" "$U/TiffFields.java" "$U/ExifOrientation.java" "$U/MpfIndex.java" "$U/OutputProfile.java" "$U/OutputStore.java" "$U/CandidateArchive.java" "$U/AutoJournal.java" "$U/RecoveryLedger.java" "$U/BetaOutputPolicy.java" "$U/UsbLiveWork.java" "$U/BetaCaptureStore.java" "$U/BetaUploadStore.java" "$U/UsbThermalPolicy.java" "$U/UsbDiagnosticTrace.java" "$U/PreviewIdentity491.java" "$U/UsbDiagnostics.java" $(find beta-tests/diagnostic-stubs -name '*.java') beta-tests/BetaCaptureStoreTest.java beta-tests/UsbDiagnosticTraceTest.java beta-tests/UsbDiagnosticsSnapshotTest.java
java -cp "$OUT" app.lensdrop.transfer.usb.UsbDiagnosticTraceTest
java -cp "$OUT" app.lensdrop.transfer.usb.UsbDiagnosticsSnapshotTest
