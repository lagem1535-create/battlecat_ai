#!/usr/bin/env bash
# BCU 공식 저장소의 정해진 버전을 받아 패드용 수정을 적용하고 APK를 만듦
set -euo pipefail
cd "$(dirname "$0")"
ANDROID_REV=86400116299340f24aea5e80fc38951a8bb08d93
ENGINE_REV=f322b91e56b4ad76c0c728fd5178dbb51517076a
W=work/app-src
rm -rf work && mkdir -p work
git clone -q https://github.com/battlecatsultimate/BCU_Android.git "$W"
git -C "$W" checkout -q "$ANDROID_REV"
rm -rf "$W/app/src/main/java/common"
git clone -q https://github.com/battlecatsultimate/BCU_java_util_common.git "$W/app/src/main/java/common"
git -C "$W/app/src/main/java/common" checkout -q "$ENGINE_REV"
python3 tools/prepare.py "$W"
python3 tools/patch.py "$W"
echo "sdk.dir=${ANDROID_HOME:?ANDROID_HOME이 필요해요}" > "$W/local.properties"
if [ "${1:-}" = "--source-only" ]; then exit 0; fi
chmod +x "$W/gradlew"
(cd "$W" && ./gradlew --no-configuration-cache :app:assembleRelease -x lintVitalRelease -x lintVitalAnalyzeRelease)
mkdir -p out && cp "$W/app/build/outputs/apk/release/app-release.apk" out/nyangsim-pad.apk
echo "완료: out/nyangsim-pad.apk"
