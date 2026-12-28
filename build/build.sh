#!/usr/bin/env bash
# GameBud 汤姆猫 · 手工构建脚本（aapt2 → javac → d8 → zipalign → apksigner）
# 依赖：JDK 17、Android SDK Platform 34、Build-Tools 34.0.0、Python3 + Pillow
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}}"
BT="$SDK/build-tools/34.0.0"
AJ="$SDK/platforms/android-34/android.jar"
JAVA_BIN="${JAVA_HOME:-/usr/lib/jvm/temurin-17}/bin"
JAVAC="$JAVA_BIN/javac"
KEYTOOL="$JAVA_BIN/keytool"

if [ ! -x "$JAVAC" ]; then JAVAC="$(command -v javac)"; fi
if [ ! -x "$KEYTOOL" ]; then KEYTOOL="$(command -v keytool)"; fi
if [ ! -x "$BT/aapt2" ]; then
  echo "找不到 aapt2：$BT/aapt2（请安装 Android SDK Build-Tools 34.0.0）" >&2
  exit 1
fi

echo "== 0. 生成各密度扁平 PNG 图标"
python3 build/make_icons.py

rm -rf build/gen build/classes build/dex build/res.zip build/base.apk build/aligned.apk build/GameBud_Tom.apk
mkdir -p build/gen build/classes build/dex

echo "== 1. aapt2 compile"
"$BT/aapt2" compile --dir app/res -o build/res.zip

echo "== 2. aapt2 link"
"$BT/aapt2" link -o build/base.apk -I "$AJ" --manifest app/AndroidManifest.xml \
  -A app/assets --java build/gen build/res.zip \
  --min-sdk-version 26 --target-sdk-version 34 --auto-add-overlay

echo "== 3. javac"
"$JAVAC" -encoding UTF-8 -source 1.8 -target 1.8 -Xlint:none -bootclasspath "$AJ" \
  -d build/classes $(find app/java build/gen -name '*.java')

echo "== 4. d8"
"$BT/d8" --lib "$AJ" --min-api 26 --output build/dex $(find build/classes -name '*.class')

echo "== 5. 加入 classes.dex"
(cd build && zip -q -j base.apk dex/classes.dex)

echo "== 6. zipalign"
"$BT/zipalign" -f -p 4 build/base.apk build/aligned.apk

echo "== 7. 签名"
KS="build/gamebud_tom.keystore"
if [ ! -f "$KS" ]; then
  "$KEYTOOL" -genkeypair -keystore "$KS" -storepass gamebud2026 -keypass gamebud2026 \
    -alias gamebud -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=GameBud Tom, OU=Personal, O=GameBud, L=Xingtai, ST=Hebei, C=CN"
fi
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:gamebud2026 --key-pass pass:gamebud2026 \
  --ks-key-alias gamebud --out build/GameBud_Tom.apk build/aligned.apk

echo "== 8. 校验"
"$BT/apksigner" verify --verbose build/GameBud_Tom.apk
"$BT/aapt2" dump badging build/GameBud_Tom.apk | sed -n '1,6p'
sha256sum build/GameBud_Tom.apk
ls -la build/GameBud_Tom.apk
