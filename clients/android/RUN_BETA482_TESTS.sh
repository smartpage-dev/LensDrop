#!/bin/sh
set -eu
cd "$(dirname "$0")"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
SRC=app/src/main/java/app/lensdrop/transfer
javac --release 17 -d "$OUT" "$SRC/TicketProtocol.java" "$SRC/TicketWirePacing.java" "$SRC/TicketLayout48.java" "$SRC/GameBoyPhoto48.java" "$SRC/TicketPacket48.java" beta482-tests/Beta482Test.java
java -cp "$OUT" app.lensdrop.transfer.Beta482Test
