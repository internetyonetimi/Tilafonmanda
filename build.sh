#!/usr/bin/env bash
# Tilafonmanda APK derleme betiği (Gradle gerektirmez).
# Gerekenler: JDK 17+, Android SDK (platforms;android-34 ve build-tools;36.0.0)
#   KEY_PASS='gizli-sifre' ANDROID_HOME=/yol/android-sdk ./build.sh
# İmza şifresi KEY_PASS ortam değişkeninden okunur; betikte varsayılan şifre yoktur.
# İsteğe bağlı: KEYSTORE (varsayılan key.jks), KEY_ALIAS (varsayılan k).
# İmza anahtarı yoksa KEY_PASS ile otomatik oluşturulur (depoya eklemeyin).
set -e
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-$HOME/Android/Sdk}"
BT="$SDK/build-tools/36.0.0"
AJ="$SDK/platforms/android-34/android.jar"
KS="${KEYSTORE:-key.jks}"
ALIAS="${KEY_ALIAS:-k}"
if [ -z "$KEY_PASS" ]; then
    echo "Hata: KEY_PASS ortam değişkeni boş. Örnek: KEY_PASS='gizli-sifre' ./build.sh" >&2
    exit 1
fi
PASS="$KEY_PASS"
export PASS

rm -rf build && mkdir -p build/gen build/classes build/dex
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -I "$AJ" --manifest AndroidManifest.xml --min-sdk-version 21 --target-sdk-version 34 \
    -A assets -o build/base.apk build/res.zip --java build/gen
javac -nowarn --release 8 -classpath "$AJ" -d build/classes $(find src build/gen -name '*.java')
"$BT/d8" --min-api 21 --lib "$AJ" --output build/dex $(find build/classes -name '*.class')
cp build/base.apk build/unsigned.apk
(cd build/dex && zip -q ../unsigned.apk classes.dex)
"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk
[ -f "$KS" ] || keytool -genkeypair -keystore "$KS" -alias "$ALIAS" -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass:env PASS -keypass:env PASS -dname "CN=Tilafonmanda"
"$BT/apksigner" sign --ks "$KS" --ks-key-alias "$ALIAS" --ks-pass env:PASS --key-pass env:PASS \
    --out build/tilafonmanda.apk build/aligned.apk
echo "Hazır: build/tilafonmanda.apk"
