#!/bin/sh
set -eu
cd "$(dirname "$0")"
python3 tools/h51231/test_first_folder.py
if command -v javac >/dev/null 2>&1; then
  tmp="$(mktemp -d)"
  trap 'rm -rf "$tmp"' EXIT HUP INT TERM
  javac -d "$tmp" tools/h51231/FirstFolderRouteContractTest.java
  java -cp "$tmp" FirstFolderRouteContractTest
else
  echo 'Java tests skipped (javac missing). Python tests were run.'
fi
