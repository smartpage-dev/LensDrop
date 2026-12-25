#!/bin/sh
set -eu
cd "$(dirname "$0")"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
SRC=app/src/main/java/app/lensdrop/transfer
javac --release 17 -d "$OUT" "$SRC/TicketProtocol.java" "$SRC/TicketWirePacing.java" "$SRC/TicketLayout48.java" "$SRC/GameBoyPhoto48.java" "$SRC/TicketPacket48.java" "$SRC/TicketOverlap481.java" "$SRC/TicketTransport.java" "$SRC/TicketConnection491.java" "$SRC/TicketRasterCache491.java" $(find beta491-tests/stubs -name '*.java') beta491-tests/Beta491Test.java
java -cp "$OUT" app.lensdrop.transfer.Beta491Test
U="$SRC/usb"
javac --release 17 -d "$OUT" "$U/CopyVerifier.java" "$U/JpegStructure.java" "$U/TiffFields.java" "$U/ExifOrientation.java" "$U/MpfIndex.java" "$U/CandidateArchive.java" "$U/AutoJournal.java" "$U/RecoveryLedger.java" "$U/AcquisitionOptions.java" "$U/BurstSchedule.java" "$U/PreviewIdentity491.java" beta491-tests/Preview491Test.java
java -cp "$OUT" app.lensdrop.transfer.usb.Preview491Test
python3 beta491-tests/check_beta491.py
