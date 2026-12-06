#!/usr/bin/env bash
# Tilafonmanda APK derleme betiği (Gradle gerektirmez).
# Gerekenler: JDK 17+, Android SDK (platforms;android-34 ve build-tools;36.0.0)
#   ANDROID_HOME=/yol/android-sdk ./build.sh
# İmza: KEY_PASS=şifre ./build.sh  — key.jks yoksa bu şifreyle yeni anahtar oluşturulur (depoya eklemeyin).
set -e
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-$HOME/Android/Sdk}"
BT="$SDK/build-tools/36.0.0"
AJ="$SDK/platforms/android-34/android.jar"
PASS="${KEY_PASS:?KEY_PASS ortam değişkeni gerekli (imza anahtarının şifresi)}"

rm -rf build && mkdir -p build/gen build/classes build/dex
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -I "$AJ" --manifest AndroidManifest.xml --min-sdk-version 21 --target-sdk-version 34 \
    -A assets -o build/base.apk build/res.zip --java build/gen
javac -nowarn --release 8 -classpath "$AJ" -d build/classes $(find src build/gen -name '*.java')
"$BT/d8" --min-api 21 --lib "$AJ" --output build/dex $(find build/classes -name '*.class')
cp build/base.apk build/unsigned.apk
(cd build/dex && zip -q ../unsigned.apk classes.dex)
"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk
[ -f key.jks ] || keytool -genkeypair -keystore key.jks -alias k -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$PASS" -keypass "$PASS" -dname "CN=Tilafonmanda"
"$BT/apksigner" sign --ks key.jks --ks-pass "pass:$PASS" --out build/Tilafonmanda.apk build/aligned.apk
echo "Hazır: build/Tilafonmanda.apk"
