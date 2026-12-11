#!/bin/sh
set -eu
cd "$(dirname "$0")"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
SRC=app/src/main/java/app/lensdrop/transfer
javac --release 17 -d "$OUT" $(find ledger-tests -name '*.java') "$SRC/QueueDb.java" "$SRC/InstantQr.java" "$SRC/WatchLedger.java" "$SRC/WatchRules.java" "$SRC/SessionRules.java" "$SRC/TicketProtocol.java" "$SRC/UsbAutoLedger.java" "$SRC/GalleryLedger.java" "$SRC/TransferState.java" "$SRC/TransferLane.java" beta-tests/Beta44TransferTest.java
java -Dledger.bridge="$(pwd)/ledger-tests/bridge.py" -cp "$OUT" app.lensdrop.transfer.Beta44TransferTest
python3 beta-tests/check_beta44.py
