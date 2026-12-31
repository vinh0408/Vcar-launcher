#!/bin/bash
# Build APK không cần Android Studio: aapt + javac + dx/d8 + zipalign + apksigner
#   ./build.sh                       – VcarLauncher.apk (mặc định)
#   ./build.sh --release             – VcarLauncher-release.apk (tối ưu d8 --release, hỗ trợ KEYSTORE_FILE/OUT_APK)
#   ./build.sh --release --aosp-pip  – VcarLauncher-AOSP-PiP-release.apk (sharedUserId=android.uid.system + ký AOSP platform key)
set -e
cd "$(dirname "$0")"
BUILD_TYPE=${BUILD_TYPE:-debug}
AOSP_PIP=${AOSP_PIP:-0}
for arg in "$@"; do
  case "$arg" in
    --release) BUILD_TYPE=release ;;
    --debug) BUILD_TYPE=debug ;;
    --aosp-pip) AOSP_PIP=1 ;;
  esac
done
# Tìm Android SDK: macOS (Android Studio) → ~/Library/Android/sdk ; Ubuntu → /usr/lib/android-sdk
SDK=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
[ -z "$SDK" ] && [ -d "$HOME/Library/Android/sdk" ] && SDK="$HOME/Library/Android/sdk"
[ -z "$SDK" ] && [ -d "$HOME/Library/Developer/Xamarin/android-sdk-macosx" ] && SDK="$HOME/Library/Developer/Xamarin/android-sdk-macosx"
[ -z "$SDK" ] && SDK=/usr/lib/android-sdk
if [ -z "${SDK_JAR:-}" ]; then
  SDK_JAR=$SDK/platforms/android-23/android.jar
  [ -f "$SDK_JAR" ] || SDK_JAR=$(ls -d "$SDK"/platforms/android-*/android.jar 2>/dev/null | sort -V | tail -1)
fi
if [ -d "$SDK/build-tools/debian" ]; then BT=$SDK/build-tools/debian
else BT=$(ls -d "$SDK"/build-tools/*/ 2>/dev/null | sort -V | tail -1); BT=${BT%/}; fi
tool() { if [ -x "$BT/$1" ]; then echo "$BT/$1"; else command -v "$1" || true; fi; }
AAPT=$(tool aapt); ZIPALIGN=$(tool zipalign); APKSIGNER=$(tool apksigner); D8=$(tool d8); DX=$(tool dx)
[ -f "$SDK_JAR" ] || { echo "Không thấy android.jar. Cài SDK Platform (API 23 trở lên) hoặc đặt ANDROID_HOME / SDK_JAR."; exit 1; }
SERVICE='<service android:name=".MediaListener" android:label="@string/media_service" android:exported="true" android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE"><intent-filter><action android:name="android.service.notification.NotificationListenerService" /></intent-filter></service><service android:name=".KeyService" android:label="@string/key_service" android:exported="true" android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE"><intent-filter><action android:name="android.accessibilityservice.AccessibilityService" /></intent-filter><meta-data android:name="android.accessibilityservice" android:resource="@xml/key_service" /></service>'
AOSP_PERMS='<uses-permission android:name="android.permission.INTERNAL_SYSTEM_WINDOW" /><uses-permission android:name="android.permission.INJECT_EVENTS" /><uses-permission android:name="android.permission.ACTIVITY_EMBEDDING" /><uses-permission android:name="android.permission.ADD_TRUSTED_DISPLAY" /><uses-permission android:name="android.permission.START_ACTIVITIES_FROM_BACKGROUND" /><uses-permission android:name="android.permission.MANAGE_ACTIVITY_TASKS" /><uses-permission android:name="android.permission.MANAGE_ACTIVITY_STACKS" /><uses-permission android:name="android.permission.REAL_GET_TASKS" /><uses-permission android:name="android.permission.REMOVE_TASKS" /><uses-permission android:name="android.permission.INTERACT_ACROSS_USERS" /><uses-permission android:name="android.permission.INTERACT_ACROSS_USERS_FULL" /><uses-permission android:name="android.permission.CAPTURE_VIDEO_OUTPUT" /><uses-permission android:name="android.permission.CAPTURE_SECURE_VIDEO_OUTPUT" />'
AOSP_FP_EXPECT="c8a2e9bccf597c2fb6dc66bee293fc13f2fc47ec77bc6b2b0d52c11f51192ab8"

if [ "$AOSP_PIP" = "1" ]; then
  if [ "$BUILD_TYPE" = "release" ]; then
    DEFAULT_OUT=VcarLauncher-AOSP-PiP-release.apk
  else
    DEFAULT_OUT=VcarLauncher-AOSP-PiP.apk
  fi
elif [ "$BUILD_TYPE" = "release" ]; then
  KS_FILE=${KEYSTORE_FILE:-release.keystore}
  KS_PASS=${KEYSTORE_PASS:-vcarlauncher}
  KS_ALIAS=${KEY_ALIAS:-vcarlauncher}
  KS_KEY_PASS=${KEY_PASS:-$KS_PASS}
  KS_DNAME=${KEY_DNAME:-CN=Vcar Launcher}
  DEFAULT_OUT=VcarLauncher-release.apk
else
  KS_FILE=${KEYSTORE_FILE:-debug.keystore}
  KS_PASS=${KEYSTORE_PASS:-android}
  KS_ALIAS=${KEY_ALIAS:-carlauncher}
  KS_KEY_PASS=${KEY_PASS:-$KS_PASS}
  KS_DNAME=${KEY_DNAME:-CN=Vcar Launcher}
  DEFAULT_OUT=VcarLauncher.apk
fi

if [ "$AOSP_PIP" != "1" ]; then
  [ -f "$KS_FILE" ] || keytool -genkeypair -keystore "$KS_FILE" -storepass "$KS_PASS" -keypass "$KS_KEY_PASS" \
    -alias "$KS_ALIAS" -keyalg RSA -keysize 2048 -validity 10000 -dname "$KS_DNAME" >/dev/null 2>&1
fi

fetch_aosp_platform_key() {
  local dir=$1
  mkdir -p "$dir"
  local cert=${AOSP_CERT:-$dir/platform.x509.pem}
  local key=${AOSP_KEY:-$dir/platform.pk8}
  if [ ! -f "$cert" ]; then
    curl -fsSL "https://android.googlesource.com/platform/build/+/refs/heads/main/target/product/security/platform.x509.pem?format=TEXT" | base64 -d > "$cert"
  fi
  if [ ! -f "$key" ]; then
    curl -fsSL "https://android.googlesource.com/platform/build/+/refs/heads/main/target/product/security/platform.pk8?format=TEXT" | base64 -d > "$key"
  fi
  if command -v openssl >/dev/null 2>&1; then
    local fp
    fp=$(openssl x509 -in "$cert" -noout -fingerprint -sha256 | sed 's/.*=//' | tr -d ':' | tr 'A-F' 'a-f')
    if [ "$fp" != "$AOSP_FP_EXPECT" ]; then
      echo "Sai vân tay AOSP platform cert: $fp (kỳ vọng $AOSP_FP_EXPECT)"
      exit 1
    fi
  fi
  SIGN_CERT="$cert"
  SIGN_KEY="$key"
}

build_variant() {  # $1 = full
  local V=$1 OUT B=build/$1
  OUT=${OUT_APK:-$DEFAULT_OUT}
  rm -rf $B && mkdir -p $B/classes $B/gen/com/lamslab/launcher
  if [ "$AOSP_PIP" = "1" ]; then
    sed -e 's#package="com.lamslab.launcher"#package="com.lamslab.launcher" android:sharedUserId="android.uid.system"#' \
        -e "s#<!--AOSP_PERMS-->#$AOSP_PERMS#" \
        -e "s#<!--MEDIA_SERVICE-->#$SERVICE#" AndroidManifest.xml > $B/AndroidManifest.xml
  else
    sed -e 's#<!--AOSP_PERMS-->##' \
        -e "s#<!--MEDIA_SERVICE-->#$SERVICE#" AndroidManifest.xml > $B/AndroidManifest.xml
  fi
  # Hồ sơ xe mặc định biên dịch sẵn (CarProfile.get() lười nạp) – sinh từ assets/cars/kia-seltos-2021.json, từng dòng một để không vượt giới hạn 64 KB của hằng chuỗi
  {
    printf 'package com.lamslab.launcher;\n/** TỰ SINH bởi build.sh từ assets/cars/kia-seltos-2021.json – KHÔNG sửa tay. */\npublic final class CarProfileDefault {\n  public static final String JSON;\n  static {\n    StringBuilder b = new StringBuilder();\n'
    sed -e 's/\\/\\\\/g' -e 's/"/\\"/g' -e 's/\r$//' -e 's/.*/    b.append("&\\n");/' assets/cars/kia-seltos-2021.json
    printf '    JSON = b.toString();\n  }\n}\n'
  } > $B/gen/com/lamslab/launcher/CarProfileDefault.java
  echo "== $OUT ($BUILD_TYPE$([ "$AOSP_PIP" = "1" ] && echo ", aosp-pip"))"
  "$AAPT" package -f -m -J $B/gen -M $B/AndroidManifest.xml -S res -A assets -I "$SDK_JAR" -F $B/app.unaligned.apk
  javac -nowarn -Xlint:-options -source 8 -target 8 -encoding UTF-8 -bootclasspath "$SDK_JAR" -d $B/classes $(find src $B/gen -name '*.java')
  # Kiểm hồ sơ xe trước khi đóng gói – hồ sơ sai thì DỪNG build (tránh launcher crash vì hồ sơ mặc định hỏng)
  java -cp $B/classes com.lamslab.launcher.CarProfile assets/cars/kia-seltos-2021.json || { echo "Hồ sơ xe không hợp lệ – dừng build"; exit 1; }
  if [ "$BUILD_TYPE" = "release" ] && [ -n "$D8" ]; then
    "$D8" --release --min-api 21 --lib "$SDK_JAR" --output $B $(find $B/classes -name '*.class')
  elif [ -n "$DX" ]; then "$DX" --dex --min-sdk-version=21 --output=$B/classes.dex $B/classes
  else "$D8" --min-api 21 --lib "$SDK_JAR" --output $B $(find $B/classes -name '*.class'); fi   # build-tools mới chỉ có d8
  (cd $B && "$AAPT" add -k app.unaligned.apk classes.dex >/dev/null)
  "$ZIPALIGN" -f -p 4 $B/app.unaligned.apk $B/app.aligned.apk
  if [ "$AOSP_PIP" = "1" ]; then
    fetch_aosp_platform_key build/aosp
    "$APKSIGNER" sign --key "$SIGN_KEY" --cert "$SIGN_CERT" \
      --min-sdk-version 21 --out "$OUT" $B/app.aligned.apk
  else
    "$APKSIGNER" sign --ks "$KS_FILE" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_KEY_PASS" --ks-key-alias "$KS_ALIAS" \
      --min-sdk-version 21 --out "$OUT" $B/app.aligned.apk
  fi
  "$APKSIGNER" verify --min-sdk-version 21 "$OUT" && echo "OK -> $(pwd)/$OUT ($(du -h "$OUT" | cut -f1))"
}
rm -rf build gen
build_variant full
