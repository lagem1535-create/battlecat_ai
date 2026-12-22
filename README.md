# 냥시뮬 패드

Battle Cats Ultimate(BCU) 안드로이드판을 패드에서 쓰기 쉽게 고쳐 APK로 빌드하는 저장소예요.
BCU 코드와 게임 자료는 여기에 넣지 않아요. 빌드할 때 [공식 저장소](https://github.com/battlecatsultimate)에서 정해진 버전을 받아 수정만 적용해요.

## 바뀐 점
- 화면 너비에 맞춰 2~4열로 바뀌는 큰 카드 메뉴, SVG 아이콘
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

## 알림
비공식 팬 프로젝트예요. The Battle Cats의 캐릭터와 자료는 PONOS Corporation의 것이고, BCU는 BCU 개발팀이 만들었어요.
BCU 저장소에는 라이선스 파일이 없으므로, 빌드한 APK를 널리 배포하기 전에 개발팀에 조건을 확인해 주세요.
