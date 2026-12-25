#!/bin/sh
set -eu
cd "$(dirname "$0")"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
D=app/src/main/java/app/lensdrop/transfer
javac --release 17 -d "$OUT" "$D/usb/GroupSwitch411.java" "$D/PrintProfilePolicy.java" beta411-tests/Beta411Test.java
java -cp "$OUT" app.lensdrop.transfer.usb.Beta411Test
python3 beta411-tests/check_beta411.py
