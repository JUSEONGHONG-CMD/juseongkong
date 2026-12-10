#!/usr/bin/env bash
# 인스타 편집기 APK 만들기
# 준비: Android build-tools 35.0.1, platform android-35 (dl.google.com), JDK 17+
# 사용: BT=<build-tools 폴더> AJ=<android.jar> EDITOR=<편집기 index.html> KS=<keystore.jks> KSPASS=<비밀번호> ./build.sh
set -euo pipefail
cd "$(dirname "$0")"
rm -rf build && mkdir -p build/flat build/classes build/dex build/assets/www
python3 - "$EDITOR" <<'PY'
import sys
s=open(sys.argv[1],encoding='utf-8').read(); sh=open('shim.html',encoding='utf-8').read()
i=s.index('<head>')+len('<head>'); open('build/assets/www/index.html','w',encoding='utf-8').write(s[:i]+'\n'+sh+s[i:])
PY
"$BT/aapt2" compile --dir res -o build/flat/res.zip
"$BT/aapt2" link -I "$AJ" --manifest AndroidManifest.xml -A build/assets -o build/unsigned.apk build/flat/res.zip \
  --min-sdk-version 29 --target-sdk-version 35 --version-code "${VCODE:-1}" --version-name "${VNAME:-1.0}"
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$AJ" -classpath "$BT/core-lambda-stubs.jar" -d build/classes $(find src -name '*.java')
"$BT/d8" --min-api 29 --lib "$AJ" --output build/dex $(find build/classes -name '*.class')
(cd build/dex && zip -q -X ../unsigned.apk classes.dex)
"$BT/zipalign" -f -p 4 build/unsigned.apk build/aligned.apk
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:"$KSPASS" --ks-key-alias instaeditor --out build/insta-editor.apk build/aligned.apk
"$BT/apksigner" verify build/insta-editor.apk && echo "-> build/insta-editor.apk"
