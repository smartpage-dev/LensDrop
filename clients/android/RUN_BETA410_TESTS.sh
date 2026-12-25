#!/bin/sh
set -eu
cd "$(dirname "$0")"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
javac --release 17 -d "$OUT" app/src/main/java/app/lensdrop/transfer/usb/UsbPreviewPolicy.java beta410-tests/Beta410Test.java
java -cp "$OUT" app.lensdrop.transfer.usb.Beta410Test
python3 beta410-tests/check_beta410.py
