#!/usr/bin/env bash
set -e
cd "$(dirname "$0")"

rm -rf build/classes build/dex build/unsigned.apk FakeFOD.apk
mkdir -p build/stub_classes build/classes build/dex

if [ ! -f build/res.zip ]; then
  aapt2 compile --dir res -o build/res.zip
fi

if [ ! -d build/stub_classes/de ]; then
  javac -source 11 -target 11 -d build/stub_classes $(find stubs -name '*.java')
fi

javac -source 11 -target 11 \
  -cp libs/android.jar:libs/lottie.jar:libs/okio.jar:libs/collection.jar:libs/core.jar:build/stub_classes \
  -d build/classes $(find src -name '*.java')

d8 --min-api 31 --lib libs/android.jar --output build/dex \
  $(find build/classes -name '*.class') \
  libs/lottie.jar libs/okio.jar libs/collection.jar libs/core.jar

aapt2 link -o build/unsigned.apk -I libs/android.jar --manifest AndroidManifest.xml -A assets build/res.zip
(cd build/dex && zip -j ../unsigned.apk classes*.dex)

if [ ! -f build/debug.keystore ]; then
  keytool -genkeypair -v -keystore build/debug.keystore -storepass android \
    -alias fakefod -keypass android -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=FakeFOD,O=Dev,C=TR" >/dev/null 2>&1
fi

apksigner sign --ks build/debug.keystore --ks-pass pass:android --key-pass pass:android \
  --out FakeFOD.apk build/unsigned.apk
echo "Built $(ls -lh FakeFOD.apk)"
