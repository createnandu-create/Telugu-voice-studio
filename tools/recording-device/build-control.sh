#!/usr/bin/env bash
set -euo pipefail
root=$(pwd)
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
sdk="${ANDROID_HOME}/platforms/android-35/android.jar"
tools="${ANDROID_HOME}/build-tools/35.0.0"
cd "$out"
cat >AndroidManifest.xml <<'XML'
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="studio.recorder.fixture">
  <uses-sdk android:minSdkVersion="26" android:targetSdkVersion="35"/>
  <application android:label="Recorder test control"/>
  <instrumentation android:name=".FixtureControl" android:targetPackage="studio.recorder.fixture"/>
</manifest>
XML
mkdir classes
javac -source 8 -target 8 -classpath "$sdk" -d classes "$root/tools/recording-device/FixtureControl.java"
jar cf control.jar -C classes .
"$tools/d8" --lib "$sdk" --min-api 26 control.jar
"$tools/aapt2" link -I "$sdk" --manifest AndroidManifest.xml -o control.apk
zip -q -0 control.apk classes.dex
"$tools/zipalign" -f 4 control.apk aligned.apk
"$tools/apksigner" sign --ks "$root/offline-tts-android/signing/public-debug.keystore" --ks-pass pass:android --out "$RUNNER_TEMP/recorder-control.apk" aligned.apk
