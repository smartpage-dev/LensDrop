#!/bin/sh
set -eu
cd "$(dirname "$0")"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
SRC=app/src/main/java/app/lensdrop/transfer
javac --release 17 -d "$OUT" "$SRC/TicketProtocol.java" "$SRC/TicketLayout.java" "$SRC/GameBoyPhoto48.java" "$SRC/TicketLayout48.java" "$SRC/TicketLayoutMigration48.java" "$SRC/TicketPacket48.java" "$SRC/TicketRasterReport48.java" "$SRC/TicketWirePacing.java" ticket48-tests/Ticket48Test.java
java -cp "$OUT" app.lensdrop.transfer.Ticket48Test
python3 ticket48-tests/check_ticket48.py
