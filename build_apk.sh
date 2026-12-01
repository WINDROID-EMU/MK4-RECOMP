#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
APK_DIR="$SCRIPT_DIR/apk"
JNI_LIB="$SCRIPT_DIR/jniLibs/arm64-v8a/libMMK4RECOMP.so"
BUILD_OUT="$SCRIPT_DIR/build-apk"

SDK_ROOT="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/home/ryzen/Android/Sdk}}"
BUILD_TOOLS="$SDK_ROOT/build-tools/35.0.0"
ANDROID_JAR="$SDK_ROOT/platforms/android-35/android.jar"

AAPT2="$BUILD_TOOLS/aapt2"
D8="$BUILD_TOOLS/d8"
ZIPALIGN="$BUILD_TOOLS/zipalign"
APKSIGNER="$BUILD_TOOLS/apksigner"

if [ ! -f "$JNI_LIB" ]; then
    echo "error: missing $JNI_LIB" >&2
    exit 1
fi
if [ ! -f "$ANDROID_JAR" ] || [ ! -x "$AAPT2" ]; then
    echo "error: Android SDK platform-35 / build-tools 35.0.0 not found under $SDK_ROOT" >&2
    exit 1
fi

rm -rf "$BUILD_OUT"
mkdir -p "$BUILD_OUT/gen" "$BUILD_OUT/obj" "$BUILD_OUT/dex" "$BUILD_OUT/stage/lib/arm64-v8a"
cp -f "$JNI_LIB" "$BUILD_OUT/stage/lib/arm64-v8a/libMMK4RECOMP.so"

echo "== Compiling resources (aapt2) =="
"$AAPT2" compile --dir "$APK_DIR/res" -o "$BUILD_OUT/res.zip"
"$AAPT2" link \
    -I "$ANDROID_JAR" \
    --manifest "$APK_DIR/AndroidManifest.xml" \
    --version-code "${APK_VERSION_CODE:-1}" \
    --version-name "${APK_VERSION_NAME:-0.1.0}" \
    -A "$APK_DIR/assets" \
    --java "$BUILD_OUT/gen" \
    -o "$BUILD_OUT/unaligned.apk" \
    "$BUILD_OUT/res.zip"

echo "== Compiling Java sources =="
find "$APK_DIR/src" "$BUILD_OUT/gen" -name "*.java" > "$BUILD_OUT/java_sources.txt"
sed -i 's/.*/"&"/' "$BUILD_OUT/java_sources.txt"
javac --release 17 -cp "$ANDROID_JAR" -d "$BUILD_OUT/obj" @"$BUILD_OUT/java_sources.txt"

echo "== Building classes.dex (d8) =="
find "$BUILD_OUT/obj" -name "*.class" -exec "$D8" --min-api 28 --lib "$ANDROID_JAR" --output "$BUILD_OUT/dex" {} +

echo "== Packaging APK =="
cp -f "$BUILD_OUT/dex/classes.dex" "$BUILD_OUT/stage/classes.dex"
cp -f "$BUILD_OUT/unaligned.apk" "$BUILD_OUT/packaged.apk"
(cd "$BUILD_OUT/stage" && zip -q -r "$BUILD_OUT/packaged.apk" classes.dex lib/arm64-v8a/libMMK4RECOMP.so)

echo "== Aligning and signing APK =="
"$ZIPALIGN" -p -f 4 "$BUILD_OUT/packaged.apk" "$BUILD_OUT/aligned.apk"

KEYSTORE="$SCRIPT_DIR/debug.keystore"
if [ ! -f "$KEYSTORE" ]; then
    keytool -genkeypair -v \
        -keystore "$KEYSTORE" \
        -storepass android \
        -alias androiddebugkey \
        -keypass android \
        -keyalg RSA \
        -keysize 2048 \
        -validity 10000 \
        -dname "CN=Android Debug,O=Android,C=US"
fi

OUT_APK="$SCRIPT_DIR/MMK4RECOMP-debug.apk"
"$APKSIGNER" sign \
    --ks "$KEYSTORE" \
    --ks-pass pass:android \
    --ks-key-alias androiddebugkey \
    --key-pass pass:android \
    --out "$OUT_APK" \
    "$BUILD_OUT/aligned.apk"

"$APKSIGNER" verify --verbose "$OUT_APK"
ls -lh "$OUT_APK"
