#!/usr/bin/env bash
# 인스타 편집기 윈도우 앱(포터블 zip) 만들기
# 사용: EZIP=<electron-vX-win32-x64.zip> EDITOR=<편집기 index.html> [OUT=build/InstaEditor-win.zip] ./build.sh
# (리눅스에서 시험하려면 EZIP 에 linux-x64 zip 을 주고 OUT 을 다르게)
set -euo pipefail
cd "$(dirname "$0")"
OUT=${OUT:-build/InstaEditor-win.zip}
rm -rf build/app && mkdir -p build/app
unzip -q "$EZIP" -d build/app
R=build/app/resources/app; mkdir -p "$R/www"
cp package.json main.js preload.js icon.png icon.ico "$R/"
python3 - "$EDITOR" "$R/www/index.html" <<'PY'
import sys
s=open(sys.argv[1],encoding='utf-8').read(); sh=open('shim.html',encoding='utf-8').read()
i=s.index('<head>')+len('<head>'); open(sys.argv[2],'w',encoding='utf-8').write(s[:i]+'\n'+sh+s[i:])
PY
[ -f build/app/electron.exe ] && mv build/app/electron.exe build/app/InstaEditor.exe
rm -f build/app/resources/default_app.asar
cat > build/app/README.txt <<'TXT'
인스타 편집기 (윈도우)

1. 이 폴더를 통째로 원하는 곳(예: 문서)에 압축 풀기
2. InstaEditor.exe 실행 (처음엔 "Windows의 PC 보호" 창이 뜨면 '추가 정보' → '실행')
3. 처음 켜면 바탕화면과 시작 메뉴에 '인스타편집기' 바로가기가 저절로 생겨요
   (이 폴더를 다른 곳으로 옮겨도 다음에 켤 때 바로가기가 새 위치로 고쳐져요)

저장 위치: 사진 → 사진\인스타편집기, 영상 → 동영상\인스타편집기, 작업 파일 → 문서\인스타편집기
태블릿 작업 가져오기: 태블릿 앱에서 '작업 파일 내보내기' → .iework 파일을 PC로 옮김 → 여기서 '불러오기'
TXT
mkdir -p "$(dirname "$OUT")"; rm -f "$OUT"
python3 - build/app "$OUT" <<'PY'
import sys,os,zipfile
src,out=sys.argv[1],sys.argv[2]
with zipfile.ZipFile(out,'w',zipfile.ZIP_DEFLATED,compresslevel=9) as z:
  for root,ds,fs in os.walk(src):
    for f in fs:
      p=os.path.join(root,f); z.write(p,os.path.join('InstaEditor',os.path.relpath(p,src)))
PY
ls -la "$OUT"
