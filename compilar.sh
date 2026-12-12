#!/usr/bin/env bash
# Versión para Mac/Linux: requiere Android Studio instalado (Java + SDK).
set -e
cd "$(dirname "$0")"
: "${ANDROID_HOME:=$HOME/Library/Android/sdk}"
[ -d "$ANDROID_HOME" ] || ANDROID_HOME="$HOME/Android/Sdk"
echo "sdk.dir=$ANDROID_HOME" > local.properties
if [ -z "$JAVA_HOME" ] && [ -d "/Applications/Android Studio.app/Contents/jbr/Contents/Home" ]; then
  export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
fi
if [ ! -f arrullo-release.jks ]; then
  read -r -s -p "Contraseña para tu llave de firma (mín. 6): " PASS; echo
  keytool -genkeypair -keystore arrullo-release.jks -alias arrullo -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$PASS" -keypass "$PASS" -dname "CN=Arrullo, O=Arrullo, C=VE"
  printf "storeFile=arrullo-release.jks\nstorePassword=%s\nkeyAlias=arrullo\nkeyPassword=%s\n" "$PASS" "$PASS" > keystore.properties
fi
./gradlew assembleRelease bundleRelease
mkdir -p salida
cp app/build/outputs/apk/release/app-release.apk salida/Arrullo.apk
cp app/build/outputs/bundle/release/app-release.aab salida/Arrullo.aab
echo "Listo: salida/Arrullo.apk y salida/Arrullo.aab"
"$ANDROID_HOME/platform-tools/adb" install -r salida/Arrullo.apk 2>/dev/null || true
