#!/bin/sh
set -eu
cd "$(dirname "$0")"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
javac -d "$OUT" app/src/main/java/app/lensdrop/transfer/DirectFolderRules.java policy-tests/DirectFolderRulesTest.java
java -cp "$OUT" app.lensdrop.transfer.DirectFolderRulesTest
