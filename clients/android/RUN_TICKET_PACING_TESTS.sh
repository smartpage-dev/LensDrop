#!/bin/sh
set -eu
cd "$(dirname "$0")"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
SRC=app/src/main/java/app/lensdrop/transfer
javac --release 17 -d "$OUT" "$SRC/TicketWirePacing.java" ticket-pacing-tests/TicketWirePacingTest.java ticket-pacing-tests/TicketInfoLayout.java
java -cp "$OUT" app.lensdrop.transfer.TicketWirePacingTest
