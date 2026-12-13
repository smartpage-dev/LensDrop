#!/bin/sh
set -eu
cd "$(dirname "$0")"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
SRC=app/src/main/java/app/lensdrop/transfer
javac --release 17 -d "$OUT" "$SRC/TicketProtocol.java" "$SRC/TicketWirePacing.java" "$SRC/TicketLayout48.java" "$SRC/GameBoyPhoto48.java" "$SRC/TicketPacket48.java" beta481-tests/Beta481Test.java
java -cp "$OUT" app.lensdrop.transfer.Beta481Test
python3 beta481-tests/check_beta481.py

python3 beta481-tests/test_profile_gate.py
