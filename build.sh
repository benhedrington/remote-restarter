#!/usr/bin/env bash
# Build remote-restarter.apk without Gradle. Needs a JDK 17 and the Android SDK (platform android-34, build-tools 34.0.0).
#   ANDROID_HOME and JAVA_HOME can be set; the defaults below are where this was built.
set -euo pipefail
cd "$(dirname "$0")"
SDK=${ANDROID_HOME:-$HOME/.local/opt/android-sdk}
BT=$SDK/build-tools/34.0.0
JAR=$SDK/platforms/android-34/android.jar
export JAVA_HOME=${JAVA_HOME:-$HOME/.local/opt/jdk17}
export PATH=$JAVA_HOME/bin:$PATH
KS=${KEYSTORE:-$HOME/.local/share/remoterestarter/debug.keystore}   # keep it: a new key cannot update an installed copy

rm -rf build; mkdir -p build/classes build/dex "$(dirname "$KS")"
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -o build/base.apk -R build/res.zip -I "$JAR" --manifest AndroidManifest.xml --min-sdk-version 26 --target-sdk-version 32
javac --release 8 -Xlint:-options -cp "$JAR" -d build/classes $(find src -name '*.java')
"$BT/d8" --lib "$JAR" --min-api 26 --output build/dex $(find build/classes -name '*.class')
python3 -I - <<'PY'
import zipfile
with zipfile.ZipFile("build/base.apk", "a", zipfile.ZIP_DEFLATED) as z:
    z.write("build/dex/classes.dex", "classes.dex")
PY
"$BT/zipalign" -f -p 4 build/base.apk build/aligned.apk
[ -f "$KS" ] || keytool -genkeypair -keystore "$KS" -storepass android -keypass android -alias remoterestarter \
    -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=remoterestarter"
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:android --key-pass pass:android --out build/remote-restarter.apk build/aligned.apk
"$BT/apksigner" verify build/remote-restarter.apk && ls -l build/remote-restarter.apk
