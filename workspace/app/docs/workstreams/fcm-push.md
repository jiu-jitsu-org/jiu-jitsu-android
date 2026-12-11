# FCM 수신·알림·클릭 구현 기록

- 날짜: 2026-11-19(KST)
- 상태: Android 구현 및 빌드/단위 검증 완료, 실제 FCM/서버/웹 연동 기기 검증 대기
- 계약·설정·검증 방법: [Android FCM](../development/fcm.md)
- 입력 분석: iOS 포팅 분석 (`fcm/docs/FCM_PUSH_ANDROID_PORTING_ANALYSIS.md`)

## 구현

- 제공된 개발/운영 JSON을 `app/src/debug/google-services.json`, `app/src/release/google-services.json`으로 이동.
  표준 파일명과 소스셋으로 구별하며 Firebase BoM으로 SDK 버전을 정렬했다.
- FCM Service의 토큰 갱신/수신, 알림 채널/아이콘/권한, 직접 표시 및 SDK 자동 표시 알림의
  최초 Activity/실행 중 클릭을 연결했다. 수신만으로 이동하지 않는다.
- 세 액션의 순수 parser, 기존 URL 정책 확장, 초기화 전 마지막 클릭 보관/소비,
  WebView 부모 보존 및 최상단 중복 방지를 구현했다.
- 설치 UUID, 암호화 토큰 캐시, 폐기 대기 영속화, 계정 경계 직렬화,
  서버 등록/로그아웃, WorkManager 복구를 구현했다.
- 홈 미읽음 점과 수신/복귀/웹 스택 변경 재조회를 연결하고 계정 변경 응답을 격리했다.
- 변경 코드에는 책임·정책·플랫폼 차이·경쟁 처리 이유를 주석으로 설명했다.

## 검증

2026-11-19 실행 결과:

- `:app:assembleDebug`, `:app:assembleRelease` 성공.
- `:app:testDebugUnitTest` 4건 성공(신규 푸시 parser 3건 포함).
- `:core:data:testDebugUnitTest` 17건 성공(신규 토큰 생명주기/경쟁 테스트 8건 포함).
- `:core:webview:testDebugUnitTest --tests 'kr.bjj_oss.webview.PushDetailPolicyTest'` 신규 2건 성공.
- Google Services 생성 리소스의 project/app ID가 각 소스 JSON과 일치함을 값 출력 없이 검증.
- `git diff --check` 검증.
- 구조 검사: 기존 `feature:setting/SettingViewModel.kt`가
  `data.model.dto.request.UpdateNoticeSettingRequest`를 직접 import하여 실패한다.
  HEAD에도 있는 위반이며 이번 작업은 해당 화면/서버 설정 UX를 수정하지 않았다.
- `adb devices`에 연결 기기가 없어 실제 FCM 수신, 알림 게시, 클릭 UI 및 웹 읽음 처리를
  실행 검증하지 못했다. 스크린샷 검증은 사용자 지침에 따라 수행하지 않았다.

공통 WebView의 기존 전체 계약 테스트 실패 기록은
[WebView 개발 기록](../../../core/webview/docs/development/webview.md)에 있다. 이번 작업은 기존 테스트를 완화하지 않고
새로 확장한 상세 URL 경계만 별도 검증했다.

## 운영/후속 검증

실제 서버의 ANDROID enum·기기 UUID 수명·등록 upsert·logout 실패 후 잔여 연결 정리,
발송 payload의 notification/data 및 channel_id, 웹의 밸런스/대회/읽음 계약을 기기에서 확인한다.
서버 수신 설정 화면의 저장 UX와 Android 대회 탭 추가는 이번 요청 범위에 포함하지 않았다.
대회도 기존 홈 웹 상세로 열며 동일 상세를 강제 reload하지 않는 Android 차이를 문서화했다.
(이후 #46에서 대회 상세는 대회 탭에서 열도록 바뀜 — [FCM 지침](../development/fcm.md))
JSON 원문은 로컬 설정으로 유지했으며 커밋하지 않았다. 기존에 추적된 debug JSON의 Git 추적
해제는 별도 저장소 관리 작업이다.
