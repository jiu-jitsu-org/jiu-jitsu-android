# Shared Web Screen

- Follow the parent [AGENTS.md](../../../AGENTS.md), [WebView development](../../../core/webview/docs/development/webview.md), and [Adaptive UI](../../../core/ui/docs/development/adaptive-ui.md) guides.
- Own the web stack, authentication repository orchestration, and dialogs, sheets, choosers, and sharing.
- Do not depend on other feature implementations. Connect login through a UI slot injected by the app.
- Deliver every asynchronous result only to its originating document. Request app chrome changes through callbacks.
- Preserve parent WebViews and clean them up when permanently removed. Do not claim that drafts are restored after rotation.

WebView 이미지 입력과 `PICK_PHOTOS`는 AndroidX Photo Picker로 사진을 선택한다. 다중 선택은 요청 매수로 제한하며, 문서 선택기로 대체되는 기기에서도 결과를 전달하기 전에 같은 제한을 적용한다.

## OPEN_SUBVIEW Extension — Implemented, Awaiting User Verification

- Read the [top-bar and parent-preservation direction](workstreams/web-subview-native-chrome.md). Implementation was authorized in the follow-up request on 2026-09-07. The user will perform testing and work review for this change.
- Extend the existing entry stack within the single Activity. Create only the child as a new WebViewPage without recreating the parent.
- This module owns the native top bar and notification/more visibility state. Request system-bar changes from the app by exposing semantic state.
- Distinguish ordinary back navigation, which prioritizes web history after applying guards, from an explicit CLOSE_SUBVIEW request, which closes the top entry.
- The contracts for avoiding duplicate web headers and for notification/more behavior and visibility remain unresolved. Do not invent bridge messages or add buttons that do nothing.

## 분석 연결

- 앱이 넣는 로그인 slot에는 입구 · 이유를 `WebLoginEntry`(`LocalWebLoginEntry`)로 전달한다(`login_start`의 from · reason).
- `onOpenProfile`은 프로필을 연 웹 화면 이름(그 페이지가 알린 `screen_name`)을 함께 넘긴다. 앱이 `profile_view` from으로 쓴다.
- 웹 오류 화면 기록(`error_shown` webview_load)은 `WebViewModel`이 문서 id · 세대마다 한 번만 남긴다. WebView는 ViewModel에 두지 않는다.

## ViewModel 구현

- [WebViewModel](../src/main/kotlin/kr/bjj_oss/web/WebViewModel.kt)

## 관련 문서

- [OPEN_SUBVIEW 네이티브 상단 바와 부모 WebView 보존](workstreams/web-subview-native-chrome.md)

활성 웹 화면은 `CONTENT_CREATED` 사유를 앱에 전달한다. 알림 종·관심 대회의 직접 권한 요청은 작성 후 안내와 독립적으로 처리한다.

## 로그인 세션 복원

웹 갱신 위임 시 AppError.sessionExpired가 참일 때만 AUTH_SESSION_EXPIRED를 보낸다. 일시 실패는 다음 요청에서 다시 갱신할 수 있다.

OS 푸시로 최상단의 같은 게시글·밸런스 상세를 열면 쿼리를 제외한 경로를 비교해 그 자리에서 푸시 주소를 다시 로드한다. 로딩 중이거나 키보드가 열려 있으면 클릭만 소비해 현재 문서와 입력 상태를 보존한다.

홈·대회·상세의 문서 또는 세션 준비가 연결 문제로 실패하면 “연결이 불안정해요”를 표시한다. 선택된 최상단 화면이 RESUMED 상태에서 인터넷 연결을 1초 유지하면 한 번 재시도한다. 그 밖의 일반 로드 실패는 “잠시 문제가 생겼어요”와 수동 재시도를 제공한다.

약관·공지와 홈·대회·글 상세의 수동 재시도에는 회색 공통 버튼 “다시 시도”를 사용한다. 문서 하단 닫기 버튼의 모서리 반경은 펼쳤을 때 15dp, 스크롤로 축소했을 때 10dp다.

게스트 로그인 안내는 `AUTH_LOGIN_PROMPT.reason`에 맞춰 제목을 표시한다. 이유가 없거나 대응하는 제목이 없으면 기본 제목을 사용한다. 본문은 “커뮤니티 참여와 프로필 설정이 가능해요.”로 고정하며 버튼은 “로그인”과 “닫기”다.

앱의 만료 안내가 표시되는 동안 웹 로그인 안내 요청은 취소한다.

활성 탭의 루트 웹 시트가 열린 동안에는 네이티브 표면·로그인·IME 처리 후 뒤로 입력을 웹에 전달한다. 웹은 맨 위 시트를 닫고 마지막 시트가 내려가면 `open: false`를 보낸다.

## 외부 링크

커뮤니티·대회·약관·문서 화면은 외부 웹 주소를 Android 11 이상에서 처리 가능한 앱으로 먼저 열고, 해당 앱이 없거나 Android 10 이하이면 Custom Tabs로 연다. 닫으면 기존 WebView로 돌아온다. 외부 화면이 열려 있는 동안에는 중복 실행을 막고, 전화와 이메일은 시스템 앱에 위임한다.

렌더러 종료 후 홈·대회 루트는 다시 보이는 RESUMED 시점에 현재 주소로 복구한다. 복구 문서의 첫 로드 완료 전에 다시 종료되면 수동 재시도로 전환한다. 작성·수정 서브뷰는 뒤로가기로 닫고, 종료 직전 이탈 가드가 켜졌으면 초안 유실을 알린다. 그 밖의 상세는 수동 재시도를 제공한다.

게시글 경로 `/community/{숫자 ID}`는 상하 시스템 바 뒤까지 확장한다. 웹 헤더와 댓글 입력창은 전달받은 safe-area를 사용한다. 키보드가 열리면 Compose가 IME 높이를 처리하고 웹 하단 inset은 0이 된다.

홈·대회 웹 상세는 오른쪽에서 들어오고 뒤로 가면 오른쪽으로 나간다. 전환 중에는 바로 아래 WebView가 보이며, 닫기가 끝나면 상세 WebView를 해제한다. 시스템 애니메이션이 꺼져 있으면 즉시 전환한다.
