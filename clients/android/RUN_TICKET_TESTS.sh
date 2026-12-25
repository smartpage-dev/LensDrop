#!/bin/sh
set -eu
cd "$(dirname "$0")"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
SRC=app/src/main/java/app/lensdrop/transfer
javac --release 17 -d "$OUT" $(find ledger-tests -name '*.java') $(find ticket-tests -name '*.java') "$SRC/QueueDb.java" "$SRC/InstantQr.java" "$SRC/WatchLedger.java" "$SRC/WatchRules.java" "$SRC/SessionRules.java" "$SRC/TicketProtocol.java" "$SRC/TicketLayout.java" "$SRC/TicketPhotoSelection.java" "$SRC/TicketLedger.java" "$SRC/UsbAutoLedger.java" "$SRC/UsbGuestJournal.java" "$SRC/UsbGuestRules.java"
java -cp "$OUT" app.lensdrop.transfer.TicketProtocolTest
java -cp "$OUT" app.lensdrop.transfer.TicketLayoutTest
java -Dledger.bridge="$(pwd)/ledger-tests/bridge.py" -cp "$OUT" app.lensdrop.transfer.TicketPhotoSelectionTest
python3 ticket-tests/check_ticket_layout.py
java -Dledger.bridge="$(pwd)/ledger-tests/bridge.py" -cp "$OUT" app.lensdrop.transfer.UsbGuestTicketIntegrationTest
java -Dledger.bridge="$(pwd)/ledger-tests/bridge.py" -cp "$OUT" app.lensdrop.transfer.TicketRegistrationRaceTest
java -Dledger.bridge="$(pwd)/ledger-tests/bridge.py" -cp "$OUT" app.lensdrop.transfer.TicketLedgerTest
