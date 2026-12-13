#!/bin/sh
set -eu
cd "$(dirname "$0")"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
SRC=app/src/main/java/app/lensdrop/transfer
javac --release 17 -d "$OUT" "$SRC/TicketProtocol.java" "$SRC/TicketWirePacing.java" "$SRC/TicketLayout48.java" "$SRC/GameBoyPhoto48.java" "$SRC/TicketPacket48.java" "$SRC/SavedMediaWake49.java" beta49-tests/Beta49Test.java
java -cp "$OUT" app.lensdrop.transfer.Beta49Test
python3 beta49-tests/check_beta49.py
