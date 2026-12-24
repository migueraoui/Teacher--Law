#!/bin/bash
# يبني ملف APK موقّعا من مجلد الموقع.  الاستعمال: ./build.sh /path/to/Teacher--Law
# الأدوات (Ubuntu): apt install default-jdk aapt apksigner zipalign dalvik-exchange libandroid-23-java android-framework-res
set -euo pipefail
cd "$(dirname "$0")"
SITE=${1:?مسار مجلد الموقع}
export JAVA_TOOL_OPTIONS= _JAVA_OPTIONS=
JAR=/usr/lib/android-sdk/platforms/android-23/android.jar
RES=/usr/share/android-framework-res/framework-res.apk
rm -rf build && mkdir -p build/{gen,classes,stubs,assets/www,dex}
cp -r "$SITE"/{index.html,assets,pdf} build/assets/www/
aapt package -f -m -J build/gen -M AndroidManifest.xml -S res -I "$RES"
javac -nowarn -Xlint:-options -source 8 -target 8 -encoding UTF-8 -bootclasspath "$JAR" -d build/stubs $(find stubs -name '*.java')
javac -nowarn -Xlint:-options -source 8 -target 8 -encoding UTF-8 -bootclasspath "$JAR" -classpath build/stubs -d build/classes $(find src build/gen -name '*.java')
dalvik-exchange --dex --min-sdk-version=21 --output=build/dex/classes.dex build/classes
aapt package -f -M AndroidManifest.xml -S res -A build/assets -I "$RES" -F build/app.apk build/dex
zipalign -f -p 4 build/app.apk build/aligned.apk
KEY=${KEY:-key}
source "$KEY/key.properties"
V=$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' AndroidManifest.xml)
OUT=${OUT:-build/Tachri3-Madrasi-$V.apk}
apksigner sign --ks "$KEY/release.p12" --ks-type PKCS12 --ks-key-alias app --ks-pass pass:"$PASSWORD" --min-sdk-version 21 --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true --out "$OUT" build/aligned.apk
apksigner verify --min-sdk-version 21 "$OUT" && ls -l "$OUT"
