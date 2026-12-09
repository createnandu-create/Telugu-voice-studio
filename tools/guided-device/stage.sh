#!/usr/bin/env bash
set -eu
package=in.aitechapp.teluguoffline.fresh
adb shell run-as "$package" mkdir -p files/guided-test-fixtures
adb push "$RUNNER_TEMP/guided-fixtures" /data/local/tmp/
for path in "$RUNNER_TEMP/guided-fixtures/"*; do
  name=$(basename "$path")
  adb shell "cat /data/local/tmp/guided-fixtures/$name | run-as $package sh -c 'cat > files/guided-test-fixtures/$name'"
  expected=$(stat -c '%s' "$path")
  actual=$(adb shell run-as "$package" stat -c %s "files/guided-test-fixtures/$name" | tr -d '\r')
  echo "$name staged $actual / $expected bytes"
  test "$expected" = "$actual"
done
