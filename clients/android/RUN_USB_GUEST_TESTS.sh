#!/bin/sh
set -eu
cd "$(dirname "$0")"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
SRC=app/src/main/java/app/lensdrop/transfer
javac --release 17 -d "$OUT" ledger-tests/android/content/Context.java ledger-tests/org/json/JSONObject.java ledger-tests/org/json/JSONArray.java "$SRC/TicketProtocol.java" "$SRC/UsbGuestRules.java" "$SRC/UsbGuestJournal.java" beta-tests/UsbGuestJournalTest.java
java -cp "$OUT" app.lensdrop.transfer.UsbGuestJournalTest
python3 beta-tests/check_usb_guest_ui.py
