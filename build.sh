#!/bin/sh
# Video oynatici APK.sini Gradle olmadan, SDK araclariyla derler.
# Kullanim:  sh build.sh            -> build/oynatici.apk
#            sh build.sh kur        -> derler ve cihaza kurar (adb install -r)
# Gerekenler: Android SDK (build-tools 34, platforms/android-34), JDK 17.
set -e
cd "$(dirname "$0")"

SDK="${ANDROID_SDK:-${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}}"
[ -n "$SDK" ] || { [ -d "$HOME/Android/Sdk" ] && SDK="$HOME/Android/Sdk"; }
# Android Studio's default location on Windows (Git Bash).
[ -n "$SDK" ] || { [ -n "${LOCALAPPDATA:-}" ] && [ -d "$LOCALAPPDATA/Android/Sdk" ] && SDK="$LOCALAPPDATA/Android/Sdk"; }
[ -n "$SDK" ] || { echo "Android SDK bulunamadi (ANDROID_SDK)" >&2; exit 1; }

JAR=$(ls -1 "$SDK"/platforms/android-34/android.jar 2>/dev/null | head -1)
BT=$(ls -1d "$SDK"/build-tools/34.* 2>/dev/null | sort -V | tail -1)
[ -f "$JAR" ] || { echo "platforms/android-34/android.jar yok" >&2; exit 1; }
[ -d "$BT" ]  || { echo "build-tools 34 yok" >&2; exit 1; }
tool() { for n in "$1" "$1.exe" "$1.bat"; do [ -f "$BT/$n" ] && { echo "$BT/$n"; return; }; done; echo "$1 yok" >&2; exit 1; }
AAPT2=$(tool aapt2); D8=$(tool d8); ZIPALIGN=$(tool zipalign); APKSIGNER=$(tool apksigner)

# Imza anahtari kalici tutulur: guncellemeler ayni anahtarla imzalanmazsa
# Android "imza uyusmuyor" diyerek kurmayi reddeder. Yerel bir anahtardir.
KS=imza.keystore
if [ ! -f "$KS" ]; then
  keytool -genkeypair -keystore "$KS" -storepass oynatici -keypass oynatici \
    -alias oynatici -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Video oynatici" >/dev/null 2>&1
  echo "yeni imza anahtari: $KS"
fi

rm -rf build && mkdir -p build/classes build/dex

# 1) Manifest -> taban APK (kaynak dosyasi yok; simge ve tema cerceveden gelir)
"$AAPT2" link --manifest AndroidManifest.xml -I "$JAR" -o build/base.apk

# 2) Java -> class -> dex
javac -source 11 -target 11 -Xlint:-options -Werror -encoding UTF-8 \
  -cp "$JAR" -d build/classes $(find src -name '*.java')
"$D8" --min-api 29 --lib "$JAR" --output build/dex $(find build/classes -name '*.class')

# 3) dex'i ekle, hizala, imzala
(cd build/dex && jar -u -M -f ../base.apk classes.dex)
"$ZIPALIGN" -p -f 4 build/base.apk build/aligned.apk
"$APKSIGNER" sign --ks "$KS" --ks-pass pass:oynatici --key-pass pass:oynatici \
  --out build/oynatici.apk build/aligned.apk
"$APKSIGNER" verify build/oynatici.apk
echo "OK: $(pwd)/build/oynatici.apk"

if [ "$1" = "kur" ]; then
  MSYS_NO_PATHCONV=1 adb ${ADB_DEVICE:+-s "$ADB_DEVICE"} install -r build/oynatici.apk
fi
