# 공통 WebView 개발 지침

상태: Current. [분석·작업 계획](../workstreams/shared-webview.md)과
[ADR 0003](../../../../app/docs/architecture/decisions/0003-isolate-shared-webview-runtime.md)을 먼저 읽는다.

## 당겨서 새로고침

`WebContentRoute(pullToRefreshEnabled = true)`로 화면별로 켠다. 기본값은 `false`이며
홈·대회 탭과 MY 커뮤니티 호출부에서 켠다. `headerTint`를 지정하면 홈 헤더와 밴드가
그 색을 사용한다. 상세는 독립된 연파랑 밴드를 사용한다.

| 화면 | 손과 문구 | 손을 뗀 뒤 문서 로드 |
|---|---|---|
| 홈 | 기본 파란 손, 헤더 색이 있으면 흰 손. 피드 문구 | 즉시 |
| 대회 목록 | 흰 손과 대회 문구 | 즉시 |
| 상세 | 파란 손과 피드 문구 | 350ms 후에도 같은 상세가 활성 상태이면 실행 |
| 커뮤니티 작성·수정, 키보드·웹 시트 표시 중 | 새 당김 비활성 | — |

웹이 스크롤을 소비한 다음 실제로 열린 밴드 높이로 진행률을 계산한다. 24dp부터 글자가
나타나고 56dp에 완전히 보인다. 80dp를 위로 통과할 때마다 약한 햅틱을 주며 192dp에서
밴드 높이를 제한한다. 80dp 이상에서 놓으면 콘텐츠와 밴드가 300ms 동안 80dp로
안착한다. 원본에 손가락 이동량 변환식이 없어 Android는 WebView 높이와 0.55 계수로
점차 저항이 커지는 곡선을 적용한다.

`:core:webview`는 최초 터치 대상과 스크롤 가능한 DOM 조상의 최상단 여부를 확인하고
메인 문서 reload 결과를 전달한다. `:feature:web`은 entry별로 밴드와 타이머를 보유한다.
기존 브리지의 READY는 인증 재동기화를 담당하고, 새로고침 성공 표시는 교체된 주 문서의
로드 완료를 기준으로 800ms 유지한다. 오류는 성공 대기 없이 300ms 동안 닫는다.
5색 파티클은 안착 위치의 중앙에서 독립적으로 그리며 밴드가 닫혀도 남은 수명만큼 재생한다.

안착 위치의 기준은 네이티브 헤더와 시스템 바 여백을 적용한 WebView 본문이다.
연속된 창에서는 본문 전체, 세로 분리 힌지에 걸친 본문에서는 당김을 시작한 쪽의 중앙에
문구와 입자를 배치한다. 가로 힌지를 걸치는 단일 문서는 본문 상단이 속한 패널에 표시한다.
회전·폴드 자세 변경 시 진행 중 드래그를 취소하고 이미 발행한 reload와 완료 타이머는 유지한다.

## 루트 상단 바와 OPEN_SUBVIEW

홈 루트에는 OSS 로고와 검색, 로그인 상태에서는 알림함과 미읽음 점을 표시한다.
검색과 알림은 각각 같은 origin의 `/community/search`, `/community/notifications`를 보존 스택의 자식으로 연다.
카테고리 칩은 웹이 그리고 MY의 커뮤니티 활동은 기존 `/community/me`로 연결한다.
홈 루트 바탕은 HOME_HEADER_TINT, 웹 유리 면, 기본색(#FAFAFA) 순으로 결정한다.
상태바와 헤더의 실측 높이를 반영하고 유리 모드에서는 웹이 헤더 뒤까지 그린다.
웹 시트 딤은 불투명 헤더 전체에, 유리 모드에서는 네이티브 전경에만 적용한다.
풀다운 새로고침은 홈 tint를 유지한다. 일반 탐색과 오류는 문서 상태를 초기화한다.
부모 entry는 document.id를 키로 보존하고 자식에는 홈 헤더를 표시하지 않는다.

네이티브 push는 루트에서만 허용하며 세션 준비/로그인/네이티브 표면/파일 선택/유효 문서의 back guard 중에는
진입하지 않는다. 첫 push 직후 루트 조건이 해제되어 연속 클릭으로 중복 push하지 않는다.
자식은 기존 OPEN_SUBVIEW와 동일한 initializeBridgeOnPageFinished 옵션으로 생성하고 부모에는 탐색을 강제하지 않는다.
로그인이 필요하면 기존 웹 로그인 브리지 흐름을 사용하며 네이티브에서 인증 요구를 추측하지 않는다.
기존 subviewActions/WebSubviewActions는 호출부 호환을 위해 유지하나 더 이상 UI에 적용하지 않는다.
서브뷰 복귀는 시스템 Back 또는 웹의 기존 CLOSE_SUBVIEW를 사용한다.
일반 Back의 IME/guard/히스토리 처리와 부모 WebView 보존 정책은 유지한다.
이전 투명 서브뷰 상단 바 요구사항은 [과거 구현 기록](../../../../feature/web/docs/workstreams/web-subview-native-chrome.md)을 참고한다.

## 소유권과 구현 순서

1. 웹 메시지/화면 계약 변경 여부를 인수인계 문서와 대조한다.
2. URL·전송·수명 처리는 core:webview, 화면/표면 처리는 feature:web에 둔다.
3. 인증·BFF HTTP·쿠키는 core:data repository를 통해 처리한다.
4. 앱은 로그인 화면 slot과 chrome 상태만 연결한다. pass-through UseCase를 추가하지 않는다.
5. 순수 정책/상태 테스트 → 모듈 컴파일 → 앱 빌드 → 실기기 검수를 진행한다.

## 반드시 지킬 계약

- origin은 scheme/host/port로 검증한다. userinfo, 임의 scheme, API 화면, 미구현 경로는 거절한다.
- 개발 WEB_ORIGIN과 운영 WEB_ORIGIN은 독립 설정이다. API 주소로부터 추측하지 않는다.
- AppBridge.postMessage(String)를 모든 인스턴스에 로드 전에 등록한다.
- JSON 필드 타입을 검증하고 JSON serializer로 JS 문자열을 escape한다. 전체 payload를 로그에 쓰지 않는다.
- `OPEN_USER_PROFILE`의 payload에는 JSON 정수 `userId`(Kotlin `Int`)와 Boolean `isMe`가 모두 필요하다. 필드가 누락되거나 타입이 잘못되면 메시지를 무시한다.
- `ANALYTICS_EVENT`는 이름 형식, 키 규칙 · 예약 키(`surface` · `search_term` · `user_id` · `analytics_id`) · 예약 접두어, 값(문자열 100자 이하 · ±2^53 정수), 꼬리표 24개 이하만 검사한다. 이벤트별 꼬리표 목록은 두지 않는다 — 웹이 꼬리표를 더해도 앱 배포 없이 기록된다. 이벤트 이름 사전은 app `AppAnalytics` 한 곳에 둔다(iOS와 같음). 키 규칙 · 개수 · 길이는 `AppAnalytics.isRecordable`과 같게 유지한다.
- 문서 시작마다 generation/ready/guard/대기 결과를 초기화한다. READY 전 요청은 수신하고 응답만 대기한다.
- onPageFinished 자체를 READY나 인증 ACK로 간주하지 않는다. 아래 임시 예외에서는 동일한 준비 검사를 시도하는 계기로만 사용한다. 반복 READY에 토큰/reload를 반복하지 않는다.
- 결과는 webViewId + generation + requestId에 묶는다. 재생성·닫힘 이후 결과는 폐기한다.
- 확인창·시트는 한 번만 응답한다. 표시 불가면 dismiss한다. back guard 중에는 BACK_PRESSED 후 기다린다.
- 초기 SSR 전 쿠키 callback을 기다린다. CookieJar와 CookieManager는 별도 저장소다.
- refreshToken은 브리지로 노출하지 않는다. 전체 앱 갱신은 한 경로로 직렬화한다.
- logout/계정 전환은 auth generation을 올려 늦은 refresh 성공을 폐기한다.
- 서브 화면을 열 때 부모를 유지한다. 돌아올 때 reload/가짜 DOM 이벤트로 갱신을 흉내 내지 않는다.
- 시스템 바는 app, 전달받은 padding/IME 적용은 웹 화면이 소유한다. WebView를 세로 스크롤에 넣지 않는다.
- 파일 선택은 표준 chooser만 사용하고 취소/문서 교체에 null을 한 번 반환한다. 업로드는 웹 책임이다.
- SSL 오류는 cancel, mixed content/file access는 금지, third-party cookie는 비활성화한다.
- onConsoleMessage 원문 수집과 인증 HTTP profiler는 금지한다.

## 설정 변경 (글꼴 · 디스플레이 크기)

MainActivity는 다크 모드 · 글꼴 · 디스플레이 크기 · 언어 변경을 재생성 없이 받으므로 WebView가 살아남는다([app module](../../../../app/docs/module.md)).

- textZoom은 `RootScrollWebView`만 맞춘다: 설정 변경 · 창 부착 때 Chromium 기본값과 같은 `(int) (fontScale * 100)`. 다른 곳에서 textZoom을 바꾸지 않는다.
- 디스플레이 크기가 바뀌면 폭(px)이 같아도 CSS px 비율이 바뀐다. 하단 · 헤더 인셋은 문서에 px 원값을 두고 설정 변경 때와 `resize` 때 현재 `innerWidth`로 다시 환산한다(렌더러의 배율 반영이 주입 스크립트보다 늦을 수 있음). 당김 판정 거리(touch slop)도 매번 읽는다.
- 굵은 글꼴(fontWeightAdjustment)이 웹 본문에 반영되는지는 확인 필요(WebView 소스에서 처리 경로를 찾지 못함).
- 팝업용 일회성 WebView(`WebViewPage` 멀티 윈도우)는 맞추지 않는다. 네트워크를 막고 곧 파기된다.

## 빌드 설정

`local.properties` 또는 Gradle `-P`에 따옴표 없는 origin 값을 지정한다.
`DEV_WEB_ORIGIN`은 debug, `WEB_ORIGIN`은 release에만 사용한다. 기본값은 사용자에게 확인한 개발/운영 프런트엔드다.
빈 값 또는 잘못된 값을 주입하면 앱은 연결 준비 안내를 표시한다. 운영은 HTTPS만 허용한다.
로컬 HTTP는 debug의 localhost/127.0.0.1/10.0.2.2만 허용한다. 권장 경로는
`adb reverse tcp:3000 tcp:3000` + `http://localhost:3000`이다.
빌드 설정과 실제 Next BFF의 백엔드 환경을 반드시 함께 확인한다.

## 검증

```bash
./gradlew :core:webview:testDebugUnitTest :core:data:testDebugUnitTest :feature:web:compileDebugKotlin :app:assembleDebug --no-daemon
bash scripts/check-architecture.sh
```

실기기에서는 인수인계 §12.2를 사용한다. 필수 항목은 첫 SSR/만료/동시 refresh/logout 경쟁,
작성 back/IME, 같은 requestId 격리, chooser 취소·회전, 목록 visibility 복귀,
오프라인/SSL/READY timeout, 최소/대표/최신 WebView와 큰 글꼴이다.
실제 웹 서버 없이 웹 기능 검수 통과를 선언하지 않는다. WebView는 Layoutlib 스크린샷으로
검증할 수 없으므로 플랫폼 UI/웹 화면은 기기 검수, 순수 네이티브 UI는 필요 시 별도 preview를 쓴다.

## 출시 전 공동 조치

웹의 세션 GET/POST/DELETE 경쟁, 로그인 후 SSR 갱신, 목록 복귀 이벤트,
민감 로그, 신고 customText, 태그, Android 설치 fallback은 앱만으로 고칠 수 없다.
명시적 복귀/세션 ACK/capabilities는 현재 계약에 없으므로 임의 메시지를 추가하지 않는다.
계정 전환은 기존 WebView를 폐기하고 새 쿠키를 준비한다. 이미 서버에서 진행 중인 웹 세션
쓰기의 완전한 취소는 보장할 수 없으므로 웹의 세대 검사/직렬화 완료가 출시 조건이다.

참고: [WebView API](https://developer.android.com/reference/android/webkit/WebView),
[브리지 보안](https://developer.android.com/privacy-and-security/risks/insecure-webview-native-bridges),
[CookieManager](https://developer.android.com/reference/android/webkit/CookieManager),
[파일 chooser](https://developer.android.com/reference/android/webkit/WebChromeClient).

## 재사용 API

`WebContentRoute(padding, onFullscreenChanged, loginContent, initialPath)`를 app 내에서 조합한다.
`initialPath`는 `/`, `/community/3`, 정책 경로 등 allowlist에 있는 상대 경로다.
`loginContent`는 완료 callback에 성공 true, 건너뛰기/뒤로가기 false를 전달한다.
다른 앱 화면에서도 같은 runtime을 사용할 때는 직접 WebView를 새로 설정하지 말고
`WebViewPage`와 `WebPageView`를 사용한다. 허용 경로가 늘면 WebUrlPolicy와 계약 테스트를 함께 변경한다.

## 계측 테스트 환경

이 환경의 Gradle connectedDebugAndroidTest 실행기는 종료 후 대상 앱을 자동 제거했다.
기존 로그인/웹 저장소를 보존해야 하는 개발 기기 대신 테스트 전용 에뮬레이터에서 실행한다.
테스트 후 `./gradlew :app:installDebug`로 최종 앱을 다시 설치하고 필요하면 재로그인한다.

## OPEN_SUBVIEW READY 임시 보완

사용자 요청으로 OPEN_SUBVIEW에서 생성한 WebView에만 initializeBridgeOnPageFinished를 켠다.
웹 WEBVIEW_READY와 onPageFinished는 같은 tryInitializeBridge(generation)를 사용하며,
현재 문서/origin/수신 함수 검사에 성공했을 때만 READY 처리와 초기 인증 전달을 실행한다.
루트 및 initialPath 직접 진입은 기존 웹 READY 방식이며, OPEN_SUBVIEW 자식의 다시 시도는 옵션을 유지한다.
수신 함수 미등록만 즉시 실패시키지 않고 다음 완료/READY 이벤트를 기다린다. 검사 도중 완료 이벤트는
한 번 보관해 재시도하며, 성공 후 중복 초기화는 차단한다. 기존 20초 제한과 HTTP/SSL 오류 처리는 유지한다.
페이지 완료 이후에도 내부 웹 처리기가 준비되지 않은 문제까지 해결하는 계약은 아니다.
테스트·빌드·작업 검토는 사용자 요청에 따라 실행하지 않았다.

## 가입 서비스 약관 열람 (2026-10-25)

`SignUpBottomSheet`의 서비스/개인정보/마케팅 상세보기 → `LoginScreen.serviceTermsContent` slot →
app의 `ServiceTermsDialog` → `feature:web.ServiceTermsContent` 순서로 연결한다.
`core:model.AgreementPolicyType` enum을 모든 단계에 전달하며 화면 리소스/문자열 코드와 분리한다.
만 14세 이상 항목은 문서 목적지가 없어 기존 동의 선택 동작만 유지한다.
일반 로그인과 웹에서 시작한 로그인 모두 같은 slot을 제공한다. 별도 전체 화면 Dialog가 시트 위를
덮으므로 닫기/시스템 Back 후 기존 필수·선택 동의가 유지된다. 열람 자체는 동의로 처리하지 않는다.
선택 코드는 `rememberSaveable`로 복원하고, 필수 항목 충족 여부는 선택에서 파생한다.

목적지는 `ServiceTermsContent`에서 타입으로 분기한다.
Service는 설정된 웹 origin의 `/policies/terms-of-service`, Privacy는 `BuildConfig.PRIVACY_POLICY`,
Marketing은 `BuildConfig.MARKETING_POLICY`를 사용한다. 두 BuildConfig 값은 app의 Secrets Gradle
plugin이 기존 `local.properties` 설정으로 생성하며, app이 웹 화면에 인자로 주입한다.
Privacy/Marketing에는 절대 URL을 설정한다. 이미지의 본문은 배치 참고이며 약관 문구를 앱에 복사하지 않는다. app이 Dialog의 밝은 시스템 바 대비와 safeDrawing inset을
소유한다. 네이티브 툴바 없이 상태바 아래에서 본문이 시작하고, 닫기 버튼은 탐색바 위 중앙에 뜬다.

공개 약관에 한해 `WebViewPage(bridgeEnabled = false)`를 사용한다.
`WebUrlPolicy.forDocument`는 설정된 URL의 origin과 문서 경로만 허용한다. 외부 origin의 약관도
같은 HTTPS/개발용 로컬 HTTP 규칙으로 열 수 있으며, 커뮤니티의 공통 allowlist는 확장하지 않는다.
다른 경로/origin으로 자동 리다이렉트되는 주소 대신 최종 문서 주소를 설정해야 한다.
URL이 비어 있거나 유효하지 않으면 기존 연결 준비 안내를 표시하고 닫기 버튼을 유지한다. 기존 커뮤니티 브리지 모드는
기본값 true이며 그대로 유지한다. 공개 열람 모드는 AppBridge를 등록하지 않고 pageFinished로
로딩을 끝낸다. 인증/토큰 전송, 웹 세션 준비, 파일 선택은 실행하지 않는다. URL allowlist,
SSL 취소, 20초 로드 제한, 생명주기/해제 처리는 공통 런타임을 재사용한다.

버튼의 실제 측정 높이 + 위아래 간격을 `setBottomContentInset(px)`로 전달한다.
공통 런타임은 신뢰 문서의 body 끝에 접근성에서 제외된 여백을 한 번 생성하고, 로드 완료/폭 변경 시
CSS viewport 비율로 높이를 갱신한다. 기존 body 스타일을 덮어쓰거나 WebView viewport를 줄이지
않는다. 실제 웹이 body 대신 별도 내부 컨테이너를 스크롤한다면 웹과 스크롤 영역 계약을 조정해야 한다.
로딩/오류/재시도 중에도 닫기 버튼은 유지한다.

검증 (2026-10-25): 앱 debug 빌드, 로그인 단위 테스트, 구조 검사 통과.
에뮬레이터에서 `SignUpAgreementTest`(상세보기/필수·선택/저장 상태 복원)와
`ServiceTermsWebViewTest`(로컬 HTTP 문서, 브리지 미등록, 마지막 문단 스크롤) 각 1건 통과.
기존 `WebViewTransportTest`의 READY/메시지 왕복 계측 검증도 1건 통과했다.
실제 배포 약관과 Dialog의 기기별 시스템 바/큰 글꼴 검수는 별도다. 스크린샷 검증은 수행하지 않았다.
전체 `core:webview` 단위 테스트는 9건 중 7건 통과, 변경하지 않은 계약의
`nativeSubviewPathsResolveOnlyAllowedSameOriginScreens`(notification/notifications 불일치)와
`allElevenInboundContractsDecode`(메시지 디코딩) 2건 실패로 남아 있다.

추가 변경 (2026-10-25): 타입 전달과 BuildConfig 정책 URL 분기 반영.
사용자가 직접 검증하기로 요청하여 이번 추가 변경에는 테스트 작성·실행, 빌드, 구조 검사를 수행하지 않았다.
위 검증 결과는 추가 변경 전 구현에 대한 기록이다.


## MY community activity (2026-11-10)

`ProfileCommunityDestination` reuses `WebContentRoute(initialPath = "/community/me")` and the existing
origin/session preparation. Its optional `onCloseInitialSubview` callback returns to the native MY
entry when the first pushed page closes. Nested children still close within the same retained web
stack. Home callers leave this callback unset and keep their existing feed behavior. The MY detail
has no bottom tabs. Runtime UI/web verification is reserved for the user.

## Floating dock / root scroll (2026-11-19)

- `WebContentRoute` accepts active-tab state, stable reserved height, scroll-to-top command tokens,
  root scroll/sheet reporting, and a first-load completion callback. Inactive tabs keep their host,
  pages, and DOM, with GONE/onPause, no Back handling, and no native surfaces displayed.
- `RootScrollWebView` reports native document offset/range in px, including touch momentum; the
  feature converts these values to dp. Explicit scroll-to-top is a native animated scroll, not reload.
- `SET_SHEET_OPEN` with payload `{ "open": true }` is the additional iOS-spec inbound contract.
  Only a JSON Boolean true opens it; missing/other types close it. No new ACK/capability negotiation
  is introduced. `WebViewPage` resets this document-scoped state on navigation, failure, destruction,
  renderer loss, and deactivation, so a missing close cannot permanently suppress the dock.
- The root viewport extends behind the dock. Its document-end spacer reserves R even while the
  dock is hidden. IME/web sheet changes the obscured space to zero. This is an Android DOM-based
  alternative to WKWebView.obscuredContentInsets; nested CSS scroll containers need web acceptance.
- CSS variables: `--app-tab-bar-reserved-height` is R; `--app-safe-area-inset-top` is zero below the
  native header; `--app-safe-area-inset-bottom` is the overlapped Android navigation region B
  (zero above the IME). Values are CSS px derived from actual WebView width. They are not additive
  estimates of the same space. A fixed web FAB must consume the reserved-height variable in its
  frontend layout; this Android change does not modify the separate frontend repository.
- `[scrollToTopToken]` is consumed once per page. Recreating a document consumes the current token
  without reloading it. The current native-scroll implementation targets document scrolling, not
  arbitrary nested DOM scrollers. Live DOM retention ends with Activity/process destruction.

See [dock implementation, platform decisions, and acceptance](../../../../app/docs/workstreams/bottom-navigation.md).

### Home 글래스 배경 추출 원복 (2026-11-19)

Home WebView의 하단 software Bitmap 추출/배율·좌표 재배치/80ms 지연 갱신을 제거했다.
스크롤·로드·레이아웃·READY에서 글래스 배경 갱신을 예약하지 않으며, `WebBackdropFrame`과
`observeBottomBackdrop`/`onDockBackdrop` 계약도 삭제했다. WebView는 원래 하드웨어 렌더 경로로
표시하고, 글래스 효과를 위해 `view.draw(Canvas)`를 별도로 호출하지 않는다.

홈 도크는 실제 backdrop을 제공하지 않는 `null` 상태로 기본 반투명 배경을 사용한다. 네이티브
탭의 GraphicsLayer 기반 글래스는 그대로 유지한다. 도크 숨김/맨 위로/탭 상태 보존/웹 시트/
하단 예약 공간은 최초 Bottom Navigation 요청의 동작이므로 유지한다. `RootScrollWebView`의
스크롤 보고에는 글래스 재렌더링 부수효과가 없다.

별도 대안을 이 변경에서 구현하지 않았다. 현재 조사와 제약은
[WebView 글래스 대안](../../../../app/docs/workstreams/home-webview-glass-alternatives.md)을 참고한다.

## 작성자 탭과 네이티브 프로필

홈의 목록·push·모달 상세에서 작성자를 누르면 활성 WebView 위에 프로필이 열린다.
본인은 기존 편집 MY 목적지, 타인은 회원 번호로 조회하는 공개 프로필 목적지다.
MY 커뮤니티 활동에서 본인을 누르면 MY 루트로 돌아간다. 게스트 본인 요청은 현재 문서의 로그인 안내를 연다.
대회 탭도 동일한 작성자 브리지를 사용한다. `initialPath = "/competition", useCommunityRoot = false`로
목록을 첫 entry로 열며, 대회 전용 네이티브 상단 바 구현 전까지 본문이 상태 바 아래부터 표시된다.
대회 탭에서 본인을 누르면 MY를 쌓지 않고 MY 탭으로 전환한다. 대회 탭의 열린 상세는 그대로 남는다(iOS와 같음).
대회 탭 상세가 `OPEN_HOME_FEED`를 보내면 대회 탭의 쌓인 entry를 닫고(첫 목록은 재로드하지 않음) 홈 피드로 보낸다.

AndroidX WebKit의 메시지 리스너는 기존 `AppBridge.postMessage(String)` 이름을 사용한다.
허용 origin의 메인 프레임과 활성 문서만 프로필을 열 수 있다. 리스너 미지원 WebView의
브리지는 모든 수신을 차단한다.
공개 프로필은 전체 화면 내비게이션 대화상자로 표시해 MY 활동의 중첩 WebView까지 유지한다.
회전·창 크기 변경은 MainActivity에서 처리해 같은 WebView와 입력을 유지한다.

공개 조회는 `GET /api/community/profile/{userId}`를 사용한다. `U0011`은 없는 회원이며 다른 오류는 화면에서 재시도한다.
신고·차단에는 별도로 조회한 로그인 회원 번호가 필요하다. 내 벨트 안내는 기기 기준 하루 한 번 확인하며 닫으면 7일 미룬다.
성공한 프로필 변경은 열린 문서에 `PROFILE_UPDATED`, 차단 상태 변경은 `USER_BLOCK_CHANGED`와 정수 `userId`·불리언 `blocked`를 보낸다.
등록 대회에 연결된 대회 기록을 새로 저장하면(웹의 기록 요청 · MY 추가 모두) `COMPETITION_RECORD_SAVED`와 문자열 `competitionId`도 보낸다.

## 2026-12-03 Android 브리지 계약 반영

- 문서 시작 스크립트에서 화면별 capability와 객체·문자열 송신 어댑터를 제공한다. 메인 프레임과 origin을 검증할 수 있는 WebKit 리스너가 필요하다.
- WEBVIEW_READY는 세션을 동기화하고 PAGE_READY 또는 주 문서 로드 완료는 로딩 표시를 끝낸다. 비활성 문서의 결과는 같은 세대가 다시 활성화될 때 전달한다.
- 상세 사진 요청은 AndroidX Photo Picker를 사용하며, 미지원 기기에서는 문서 선택기로 대체된다. 선택 순서대로 긴 변 2400px 이하, JPEG 품질 90으로 변환하고 원본 문서의 requestId에 회신한다. 파일 입력과 네이티브 확인·선택 UI는 동시에 열리지 않는다.
- 홈·대회 알림 요청은 앱의 알림 권한 요청과 결과를 공유한다. 콘텐츠 알림에는 requestId가 필요하다. 필터 홈 이동은 대회 ID를 우선하며 대회 기록 저장은 기존 저장 성공 이벤트를 사용한다.
- Android는 서버 발급 HttpOnly 쿠키와 기존 상세 URL 허용 경로를 유지한다. 대회 목록은 웹 헤더를 사용하므로 네이티브 헤더 가림 높이는 0이다. 홈은 실측 가림 높이를 CSS 픽셀로 전달한다.
- 디바이스 인수 시나리오는 저장소 루트의 webbridge-android.md 6절에 있다. 기기 및 FE 연동 결과는 사용자 검증 후 기록한다.
