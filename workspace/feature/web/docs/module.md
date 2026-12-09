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

## ViewModel 구현

- [WebViewModel](../src/main/kotlin/kr/bjj_oss/web/WebViewModel.kt)

## 관련 문서

- [OPEN_SUBVIEW 네이티브 상단 바와 부모 WebView 보존](workstreams/web-subview-native-chrome.md)

활성 웹 화면은 `CONTENT_CREATED` 사유를 앱에 전달한다. 알림 종·관심 대회의 직접 권한 요청은 작성 후 안내와 독립적으로 처리한다.

## 로그인 세션 복원

웹 갱신 위임 시 AppError.sessionExpired가 참일 때만 AUTH_SESSION_EXPIRED를 보낸다. 일시 실패는 다음 요청에서 다시 갱신할 수 있다.
