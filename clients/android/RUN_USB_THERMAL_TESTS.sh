#!/bin/sh
set -eu
cd "$(dirname "$0")"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
javac --release 17 -d "$OUT" app/src/main/java/app/lensdrop/transfer/usb/UsbThermalPolicy.java beta-tests/UsbThermalPolicyTest.java
java -cp "$OUT" app.lensdrop.transfer.usb.UsbThermalPolicyTest
python3 beta-tests/check_usb_beta4_ui.py

