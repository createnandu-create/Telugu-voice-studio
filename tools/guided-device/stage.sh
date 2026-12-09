#!/usr/bin/env bash
set -eu
package=in.aitechapp.teluguoffline.fresh
adb shell run-as "$package" mkdir -p files/guided-test-fixtures
for path in "$RUNNER_TEMP/guided-fixtures/"*; do
  name=$(basename "$path")
  adb exec-in "run-as $package sh -c 'cat > files/guided-test-fixtures/$name'" < "$path"
  expected=$(stat -c '%s' "$path")
  actual=$(adb shell run-as "$package" stat -c %s "files/guided-test-fixtures/$name" | tr -d '\r')
  test "$expected" = "$actual"
done
