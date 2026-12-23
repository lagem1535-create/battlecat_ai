# 냥시뮬 패드

Battle Cats Ultimate(BCU) 안드로이드판을 패드에서 쓰기 쉽게 고쳐 APK로 빌드하는 저장소예요.
BCU 코드와 게임 자료는 여기에 넣지 않아요. 빌드할 때 [공식 저장소](https://github.com/battlecatsultimate)에서 정해진 버전을 받아 수정만 적용해요.

## 바뀐 점
- 픽셀 디자인: 시작 화면과 메뉴는 기기에 있는 냥시뮬 자료(배경, 성, 캐릭터)를 앱이 직접 픽셀 그림으로 바꿔 보여 줌 (`tools/kotlin/PixelArt.java`)
- 픽셀 글꼴, 아이콘, 버튼, 창. 하얀 화면이 기본(어두운 화면은 패드 설정)
- 커스텀 공방: 적, 아군, 스테이지, 배율을 앱에서 만들고 고치기, 난이도만 고르는 빠른 스테이지, 팩 내보내기
- 몸과 동작 편집: 냥시뮬에 있는 모든 적과 아군의 부위를 동작까지 함께 가져와 붙이기, 동작을 프레임마다 기록하고 고치기 (`tools/engine/PadMotion.java`)
- 부위 떼어내기, 붙일 곳 바꾸기, 숫자로 정하기, 픽셀 그림판, 되돌리기
- 다른 캐릭터의 진짜 능력치 가져오기
- 만든 캐릭터로 바로 싸워 보기, 편성에 넣기, 진화 형태 추가와 삭제, 아군 복제
- 만든 것 모두 백업하고 되돌리기 (여섯 시간마다 자동 백업)
- 전투 장면을 픽셀로 보기, 넣은 사진의 배경 지우기
- AI 연결: Claude API, 로컬 클로드 주소, OpenAI 방식의 로컬 모델. 주소와 키는 기기에만 잠가서 저장함 (`tools/kotlin/PadAi.kt`)
- AI 도우미: 채팅, 말로 적과 아군과 스테이지 만들기, 고치기, 평가받기, 어려운 맵 공략과 추천 편성 (`PadMaker.kt`, `PadChat.kt`)
- 코드 편집기: 캐릭터와 스테이지를 글로 고치고, 줄마다 하는 일을 설명함. AI도 같은 코드를 씀 (`PadCode.java`)
- 동작 만들기: 걷기, 공격, 넉백을 골라 넣거나 코드와 AI로 만듦 (`PadMove.java`)
- 음량 올리기를 두 번 누르면 어느 화면에서나 AI 창이 뜸. 전투 중이면 전투를 멈춤 (`PadPopup.kt`)
- 재료 만들기: 배경, 성, 음악, 영혼, 속성, 무작위 적, 냥콤보, 캐릭터 묶음, 레벨 제한 (`PadPack.java`, `PadMore.kt`)
- 스테이지 규칙: 출격 제한, 특별 규칙, 도장, 적 묶음, 이어지는 스테이지, 맵 나누기
- 캐릭터의 본능, 특별한 순간의 공격, 원본 파일(imgcut, mamodel, maanim) 고치기
- 다시보기와 보던 순간부터 이어 하기, 전투 정보 (`PadReplay.kt`)
- 대결: 아군끼리, 적끼리 원래 능력 그대로 저절로 싸움 (`PadDuel.java`, `PadDuelPage.kt`)
- 깬 기록: 냥코탑과 모든 스테이지를 얼마나 깼는지 남기고 다음 스테이지로 바로 감 (`PadClear.kt`)
- 스테이지에 정해진 편성, 금지한 본능 구슬, 피버 점수표, 여러 팩 (`PadPreset.java`, `PadPacks.kt`)
- 화면 없이 빠르게 돌리는 자동 전투 (`PadSim.java`)
- 성을 치고 몇 초 뒤에 나오는 적
- 도감: 내가 만든 캐릭터와 냥시뮬의 모든 캐릭터
- 전투 준비 화면에서 적 체력과 공격력 배율 바꾸기
- 게임패드와 키보드 조작, 버튼 바꾸기
- 패드 설정 화면
- 냥코 15.7 자료에 맞는 BCU 엔진 적용 (`build.sh`의 `ENGINE_REV`)
- 오류 기록 외부 전송과 Firebase 제거

## 빌드
`main`에 올리면 GitHub Actions가 자동으로 빌드해요. Actions 실행 결과 아래의 `nyangsim-pad`에서 APK를 받을 수 있어요.

직접 빌드: `ANDROID_HOME=/경로 ./build.sh`

### 서명 키
Actions 비밀 값 `NYANG_KEYSTORE_BASE64`와 `NYANG_KEYSTORE_PASS`가 있으면 그 키로 서명해요.
없으면 매번 다른 임시 키를 써서, 새 버전을 설치하기 전에 앱을 지워야 해요.

## 함께 쓴 자료
- 글꼴 [갈무리](https://github.com/quiple/galmuri) (OFL 1.1, `tools/font/LICENSE.txt`)
- 아이콘 [pixelarticons](https://github.com/halfmage/pixelarticons) (MIT, `tools/svg/LICENSE.txt`)
- 제목 그림은 `tools/art/make_title.py`로 새로 그림. 글자 모양은 Jua (OFL 1.1, `tools/art/LICENSE-Jua.txt`)

## 알림
비공식 팬 프로젝트예요. The Battle Cats의 캐릭터와 자료는 PONOS Corporation의 것이고, BCU는 BCU 개발팀이 만들었어요.
BCU 저장소에는 라이선스 파일이 없으므로, 빌드한 APK를 널리 배포하기 전에 개발팀에 조건을 확인해 주세요.
