#!/bin/bash
# Builds arc-volume-number.apk with the Android command-line tools (no Gradle).
set -euo pipefail
cd "$(dirname "$0")"
SDK=${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}
BT=$SDK/build-tools/34.0.0; JAR=$SDK/platforms/android-35/android.jar
export JAVA_HOME=${JAVA_HOME:-$(/usr/libexec/java_home)}
rm -rf build; mkdir -p build/classes
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -I "$JAR" --manifest AndroidManifest.xml --java build/gen -o build/base.apk build/res.zip
"$JAVA_HOME/bin/javac" -nowarn -source 8 -target 8 -bootclasspath "$JAR" -d build/classes src/local/arcvolume/*.java build/gen/local/arcvolume/R.java
"$BT/d8" --release --min-api 28 --lib "$JAR" --output build build/classes/local/arcvolume/*.class
(cd build && zip -q base.apk classes.dex)
"$BT/zipalign" -f 4 build/base.apk build/aligned.apk
# Keep signing.jks: Android only accepts updates signed with the same key.
[ -f signing.jks ] || "$JAVA_HOME/bin/keytool" -genkeypair -keystore signing.jks -storepass android -keypass android \
  -alias arcvolume -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=ARC Volume Number" 2>/dev/null
"$BT/apksigner" sign --ks signing.jks --ks-pass pass:android --out arc-volume-number.apk build/aligned.apk
"$BT/apksigner" verify arc-volume-number.apk && ls -l arc-volume-number.apk
