# Android FCM 구현 및 검증

작성일: 2026-11-19(KST). 원본 정책 참고는 저장소 루트의
`fcm/docs/FCM_PUSH_ANDROID_PORTING_ANALYSIS.md`다.
아래 내용은 Android 구현이며, iOS의 구현 여부와 구별한다.

## 환경별 설정

| 빌드 | 로컬 Firebase 설정 | API / 웹 설정 |
| --- | --- | --- |
| debug | `app/src/debug/google-services.json` | `DEV_BASE_URL` / `DEV_WEB_ORIGIN` |
| release | `app/src/release/google-services.json` | `BASE_URL` / `WEB_ORIGIN` |

Google Services 플러그인의 표준 입력 파일명은 `google-services.json`이다. `dev`나 `prod`를
파일명에 붙이면 자동 탐색되지 않으므로 빌드 소스셋 이름으로 환경을 구별한다.
기존 `fcm/dev_json/`, `fcm/release_json/`의 제공 파일은 위 경로로 옮겼다.
두 설정 모두 현재 applicationId에 맞는 Android client가 있으며 서로 다른 프로젝트다.
파일 내용·프로젝트 식별값·키는 문서/로그에 복사하지 않는다.
JSON 자체는 주석을 허용하지 않으므로 설정 파일 내부 설명 대신 이 문서와 Gradle 주석에 선택 규칙을 남겼다.

Firebase 라이브러리는 버전 카탈로그의 Firebase BoM으로 정렬한다. FCM 자체 버전을 별도로
고정하지 않는다. SDK 초기화는 Firebase의 기본 InitializationProvider가 수행하며 중복 configure는 없다.
Crashlytics/Performance는 이번 FCM 작업을 위해 추가 활성화하지 않는다.

CI나 새 개발 환경에서는 각 환경의 설정을 안전한 저장소에서 해당 경로로 복원하고 빌드한다.
루트 `app/google-services.json` 하나를 공유하는 fallback은 두지 않는다.
JSON은 `.gitignore` 대상이다. **이전에 이미 Git에 추적된 debug 파일에는 ignore가 소급 적용되지 않는다.**
이번 제공값을 커밋하지 말고 저장소 관리 정책에 따라 기존 추적을 별도로 해제해야 한다.

## 책임과 상태

- `app/push`: Android 권한·채널·Firebase SDK·WorkManager·클릭 Intent 변환.
- `core:data/push`: 토큰 암호화 캐시, 설치 단위 UUID, 폐기 대기, 계정별 등록/로그아웃 HTTP.
- `PushRegistrationManager`: 등록과 세션 변경을 하나의 mutex로 직렬화한다. HTTP 인증은
  작업 시작 때의 세션 snapshot을 명시적으로 사용한다.
- `feature:web`: 기존 WebView 스택을 보존해 클릭 상세를 추가하고 서버 미읽음 점을 표시한다.
- `core:webview`: 동일 origin 및 허용 경로를 검증한다.

회원 서버 수신 토글, OS 표시 권한, FCM 토큰 연결은 다른 상태다. 이번 작업은 OS/토큰/클릭과
미읽음 점을 연결하며 기존 네이티브 수신 설정 화면의 서버 저장 UX는 변경하지 않는다.

## 토큰 수명

1. 앱 진입·로그인·둘러보기·홈 진입·앱 복귀 때는 표시 권한을 묻지 않는다(iOS와 같음). 이미 허용된 경우에만 아래 3번 흐름으로 토큰을 등록한다.
   시스템 권한 창은 글·댓글·투표 뒤 안내의 ‘알림 받기’, 웹 알림 종·관심 대회의 직접 요청, 설정 › 알림 켜기에서만 띄운다. 거절한 뒤에는 자동으로 다시 요청하지 않는다.
2. Android 13+에서 권한 미요청 상태인 회원에게 글·댓글 등록 성공 신호(`CONTENT_CREATED`)를 받은 뒤 700ms 후 또는 밸런스 게임 투표 1초 후 안내를 띄운다. ‘알림 받기’를 누르면 시스템 권한을 요청하며 응답의 분석 trigger는 각각 `content_create`, `balance_vote`다.
   이전 버전의 홈 진입 요청에서 허용하지 않아 `home_follow_up`이 남은 기기는 안내를 한 번 더 띄우고 ‘알림 받기’에서 시스템 권한을 다시 요청한다. 새로 기록하지는 않는다.
   ‘나중에’와 시트 닫기는 7일간 안내를 미루며 두 사유를 합쳐 3회면 중단한다. 웹 알림 종·관심 대회의 직접 권한 요청은 예약과 안내만 닫고 이 횟수에 포함하지 않는다. 로그아웃 중에는 안내를 띄우지 않는다.
   OS 설정에서 다시 허용하면 다음 앱 복귀에서 반영한다. Android 8+ 채널 차단도 검사한다.
3. 최초 앱 실행, 앱 복귀, 로그인/계정 변경, `onNewToken`은 같은 고유 WorkManager 체인에 작업을 추가한다.
   작업 입력에 토큰/인증정보를 넣지 않고 실행 시 SDK와 현재 세션을 읽는다.
4. 영속 폐기 대기를 먼저 처리한다. 로그인 및 표시 가능 상태에서만 SDK 토큰을 얻고
   `POST api/user/appInfo`에 `fcmToken`, `deviceId`, `osType=ANDROID`, `osVersion`을 전달한다.
5. 등록 성공은 HTTP 성공 + `success=true` + `data=true`다. 같은 프로세스의 같은 세션 세대/토큰은
   성공 후 중복 등록하지 않는다. SDK 조회 실패 시 캐시 토큰으로 등록을 복구할 수 있지만,
   캐시 등록 성공이나 중복 확인만으로 작업을 끝내지 않고 백오프로 최신 SDK 토큰을 다시 확인한다. 프로세스 재시작은 서버 upsert로 복원한다.
6. 자격정보 전용 HTTP 클라이언트는 profiler/본문 로깅/리다이렉트/자동 재시도를 사용하지 않는다.
   만료는 기존 refresh gate로 한 번 갱신하고 같은 세션에서만 재시도한다.
7. 웹/설정 로그아웃과 세션 만료는 `SessionRepository.clearSession()`으로 모인다. 계정 교체도 같은
   잠금을 사용한다. 폐기 의도 저장 → 기존 자격정보와 캐시 FCM 토큰으로 서버 logout 시도 →
   표시된 앱 알림 제거 → SDK auto-init 해제 및 토큰 폐기 → 로컬 세션 정리 순서다.
8. 서버 logout 실패도 로컬 정리를 막지 않는다. SDK 폐기 실패는 `pending_deletion`을 남기고
   게스트를 포함한 다음 작업에서 재시도한다. 폐기 완료 전에는 새 회원에 토큰을 등록하지 않는다.
   SDK 대기 제한은 15초, 각 HTTP call 제한은 8초다.
9. 일시적 실패는 네트워크 연결 조건과 30초부터 시작하는 지수 백오프로 재시도한다. 영구 API 오류는
   무한 재시도하지 않고 다음 실행/복귀/세션 이벤트에서 다시 확인한다.

설치 ID는 하드웨어 ID 대신 UUID다. 앱 데이터 삭제/재설치 시 바뀌며 push DataStore와 권한 요청
이력은 클라우드 백업·기기간 전송에서 제외한다. FCM 토큰은 Keystore AES/GCM으로 암호화한다.
앱 로그인 저장소를 비워도 폐기 대기 기록은 지우지 않는다.

## 알림 표시와 클릭

| 메시지/앱 상태 | 표시 담당 | 클릭 입력 |
| --- | --- | --- |
| notification(+data), 포그라운드 | `OssFirebaseService` → `PushNotifications` | 앱의 immutable PendingIntent |
| notification(+data), 백그라운드/일반 프로세스 종료 | Firebase SDK | launcher Activity의 `type`, `data`, `pushType` extras |
| data-only, SDK 수신 callback 도달 | `OssFirebaseService` → `PushNotifications` | 앱의 immutable PendingIntent |

서버가 기존 FCM Android notification/data 방식으로 발송한다는 전제다. 서버의 실제 전송 옵션은
별도 확인한다. 알림 채널 ID는 `oss_activity`이며 HIGH 중요도로 최초 생성한다. 사용자가 바꾼
중요도/차단은 덮지 않는다. 단색 small icon과 잠금화면 PRIVATE 가시성을 사용한다.
수신 시 화면 이동은 없다. 제목/본문이 모두 없는 data-only는 조용한 신호로 취급한다.
data-only 표시용 제목/본문은 `title`, `body` 문자열 키를 사용한다.

서버는 기본 launcher 클릭을 사용한다. 임의 `click_action`/별도 AndroidConfigV2에 대한 호환은
서버와 합의해야 하며, 이 구현은 알 수 없는 action으로 외부 컴포넌트를 실행하지 않는다.
data-only 전달은 Doze/우선순위 등 Android 제약을 받으며 강제 종료(force-stop) 후 수신을 보장하지 않는다.

| type | data | 상세 경로 |
| --- | --- | --- |
| BOARD_DETAIL | 양의 ASCII 숫자 문자열 | `/community/{id}` |
| BALANCE_DETAIL | 양의 ASCII 숫자 문자열 | `/community/balance/{id}` |
| COMPETITION_DETAIL | 양의 ASCII 숫자 문자열 | `/competition/{id}` |

type은 대소문자만 정규화한다. 공백, 숫자형 extras, 0/선행 0, URL/경로가 섞인 ID, 미지원 type은
거절한다. Android의 기존 양의 숫자 경로 정책을 유지하므로 iOS의 더 넓은 숫자 허용 범위와 다르다.

`pushType`(서버 FcmPushType)은 알림을 열어 든 기록(`push_open`의 `notice_type`)에만 쓴다. 소문자로 바꿔
사전 값일 때만 싣고 목적지를 정하지 않는다. `type` 없이 `pushType`만 있어도 알림 탭으로 보고 `push_open`을 남긴다.

최초 `onCreate`와 `onNewIntent`가 같은 parser를 사용한다. extras(`type` · `data` · `pushType`)는 읽은 뒤 제거하고 마지막 유효
클릭 하나를 SavedStateHandle에 보관한다. 공유 링크 · 앱 주소도 같은 자리에 보관한다([앱 링크 진입](../module.md#앱-링크-진입)).
스플래시 초기화를 마친 뒤 탭 화면에서 처리한다. 인증이 없으면 게스트 탭 화면에서 상세로 진입한다.
로그인 화면에 있으면(가입 진행 아님) 둘러보기처럼 게스트 탭 화면으로 넘어가 연다(iOS #375, 둘러보기 선택은 기억하지 않음).
서버 로그인 중 · 가입 약관 시트 · 닉네임 입력 중에는 보류하고, 가입을 마치거나 그만두고 로그인 화면으로 돌아오면 연다.
SNS 인증 화면으로 넘어간 단계는 보류하지 않는다(iOS와 같음 — 링크가 앱을 부르면 인증 화면이 닫혀 결과가 안 올 수 있다).
탭 이동은 지금 화면을 저장 없이 꺼낼 수 있어, 탭 루트 · 작성자 프로필 · 설정 · 알림 설정 · 분석 설정 · 약관 화면에서만 탭으로 옮겨 연다.
그 밖(설정 로그인 창, 학원 · 스타일 · 닉네임 수정, 대회 기록, 내 프로필 편집, 내 활동 · 차단 목록 웹)은 닫을 때까지 보류한다.
인사 중 클릭은 인사를 접는다. 웹 로그인/확인창/파일 선택/BACK_GUARD/준비 실패 중에는 클릭을
소비하지 않고 보류한다. 스택 반영 성공 후 요청 ID를 비교하여 한 번 소비한다.

`/competition/{id}`는 대회 탭으로 바꿔 대회 WebView 스택에, 게시글 · 밸런스 게임은 홈 탭 스택에 연다(iOS와 같음, #46).
다른 탭 스택에 쌓인 상세는 건드리지 않는다. 대회 탭에 작성자 프로필이 저장돼 있으면 닫고 연다. 기록 · 프로필 편집 같은 입력 화면이 있으면 닫지 않고, 사용자가 닫아 탭 웹이 보이면 연다.
최상단이 같은 상세(호스트 · 경로 · `utm_*` 밖 쿼리가 같음, 끝 `/` 무시)면 다시 쌓거나 reload하지 않는다. `commentId`가 다르면 새로 연다.
부모 WebView나 기존 브리지 generation은 재설정하지 않는다.

OS 푸시 클릭은 읽음 API를 직접 호출하지 않는다. 목록/읽음 처리는 기존 웹 계약에 맡기고
홈 진입·복귀·수신·상세/알림함 스택 변경에서 미읽음 수를 재조회한다. 원본 count는 Long이고
홈 벨에는 수치 대신 점을 표시한다. 로그아웃/계정 교체 후 이전 세대 응답은 점에 반영하지 않는다.

## 검증 방법

Gradle root인 `workspace/`에서 실행한다.

```bash
./gradlew :app:assembleDebug :app:assembleRelease :app:testDebugUnitTest :core:data:testDebugUnitTest --no-daemon
./gradlew :core:webview:testDebugUnitTest --tests 'kr.bjj_oss.webview.PushDetailPolicyTest' --no-daemon
bash scripts/check-architecture.sh
```

추가 단위 테스트는 세 액션/악성 입력, 환경 누락, 동일 origin, 권한 거절/게스트,
최초 등록/갱신/중복, 실패 재시도, 로그아웃 실패, 폐기 대기 복원, 계정 전환 경쟁, 취소 전파를 확인한다.

실기기에서는 개발 Firebase 프로젝트와 실제 존재하는 콘텐츠 ID를 사용하여 아래를 확인한다.

1. 권한 허용/거절, 앱·채널 차단과 OS 설정 복귀, 로그인 전/후 토큰 등록.
2. 포그라운드·백그라운드·일반 프로세스 종료에서 notification+data 수신/클릭.
3. data-only의 `title/body/type/data`, 제목/본문 없는 조용한 메시지.
4. 게시글·밸런스·대회, 서로 다른 알림 연속 클릭, 같은 상세 재클릭, 잘못된 type/data.
5. 스플래시/인사/로그인/가입/웹 작성 보호 중 클릭과 회전 후 중복 이동 여부.
6. 로그아웃·계정 교체·오프라인 폐기 실패 후 복귀와 이전 계정 알림 잔여 연결.
7. 웹 읽음 처리 이후 홈 알림 점 재조회.
8. 운영 Firebase를 포함한 release에서 등록/실제 발송, 서버의 ANDROID enum/UUID/upsert 정책.

FCM HTTP v1 발송 요청 구조 예시(테스트용 자리표시자이며 실제 토큰은 문서/로그에 기록하지 않는다):

```json
{
  "message": {
    "token": "<DEVICE_FCM_TOKEN>",
    "notification": { "title": "테스트 알림", "body": "콘텐츠 확인" },
    "data": { "type": "BOARD_DETAIL", "data": "123" },
    "android": { "priority": "HIGH", "notification": { "channel_id": "oss_activity" } }
  }
}
```

단순 Activity 클릭 진입만 확인할 때는 아래를 사용할 수 있다. 실제 FCM 전송 검증과 구별한다.

```bash
adb shell am start -n kr.bjj_oss/.MainActivity -f 0x24000000 --es type BOARD_DETAIL --es data 123
```

검증 결과와 잔여 제약은 [FCM 작업 기록](../workstreams/fcm-push.md)에 별도로 기록한다.

참고: [Firebase 수신](https://firebase.google.com/docs/cloud-messaging/android/receive-messages),
[클라이언트 설정](https://firebase.google.com/docs/cloud-messaging/android/get-started),
[Google Services 빌드별 설정](https://firebase.google.com/docs/android/google-services-plugin-and-file).
