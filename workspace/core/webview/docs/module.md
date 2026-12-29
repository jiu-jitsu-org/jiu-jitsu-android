# 공통 WebView 런타임

- [공통 정책](../../../AGENTS.md)과 [WebView 개발 지침](development/webview.md)를 따른다.
- 설정, URL 정책, 브리지 DTO/직렬화, 문서별 transport만 소유한다.
- data/domain/ui/feature/app에 의존하지 않는다. 인증 저장·로그인·게시글 API를 구현하지 않는다.
- Android View를 ViewModel/싱글톤에 보관하지 않는다. 문서 세대와 해제를 검사한다.
- 정책과 프로토콜 변경은 순수 JVM 테스트로 검증한다. 실제 WebView 동작은 기기에서 검증한다.
- `WebViewPage.failureCode`는 마지막 로드 실패의 코드(`HTTP_502`, `TIMEOUT`, `PROCESS_TERMINATED`, WebView 오류 코드)다. 오류 화면을 이미 기록했는지 같은 분석 상태는 런타임에 두지 않는다 — feature:web이 문서 id · 세대로 가른다.

## OPEN_SUBVIEW 확장 — 구현 반영, 사용자 검증 대기

- [상단 바·부모 보존 방향](../../../feature/web/docs/workstreams/web-subview-native-chrome.md)을 따른다. 2026-09-07 후속 요청으로 구현 승인됨. 이번 변경의 테스트·작업 검토는 사용자가 직접 진행한다.
- 서브 화면도 기존 WebViewPage/WebPageView와 transport를 재사용한다. 상단 바·알림·더보기 UI를 런타임에 넣지 않는다.
- 부모 유지 목적의 loadUrl/reload/clearHistory 또는 전역 pauseTimers를 추가하지 않는다. onPause를 JS 완전 정지로 설명하지 않는다.
- 문서 세대와 원래 응답 대상 검증을 유지하고 미합의 chrome/ACK 메시지를 추가하지 않는다.

글쓰기의 커뮤니티 운영정책 링크는 같은 origin의 `/policies/community-guidelines`를 자식 WebView에서 연다. 원본 쿼리의 `view=subview`는 웹 뒤로 앱바 표시용이고 `from=post_write`는 선택 사항이다. 앱바의 `CLOSE_SUBVIEW` 또는 첫 정책 화면에서의 시스템 뒤로가기는 부모 글쓰기 WebView로 복귀한다.

## 관련 문서

- [공통 WebView 개발 지침](development/webview.md)
- [공통 WebView 도입: 분석과 작업 계획](workstreams/shared-webview.md)

웹 브리지의 `CONTENT_CREATED.kind`는 `POST`, `COMMENT`, `VOTE`를 지원한다.

WebViewPage.failure는 메인 문서의 DNS 조회 실패와 오프라인 실패를 Connection으로 구분한다. 시간 초과, HTTP, SSL, READY 실패는 Other다. 렌더러 종료는 RendererGone에 문서 종료 직전 이탈 가드 상태를 담는다.

루트 문서가 로딩·실패 상태가 아니고 `SET_SHEET_OPEN`의 `open`이 참이면 뒤로 입력에 `BACK_PRESSED`를 보낸다. 닫힘 애니메이션 중 `dimmed`가 먼저 거짓이 되어도 같은 규칙을 적용하며, 기존 1초 중복 전송 방지를 공유한다.

공개 문서의 새 창 링크도 현재 문서 정책을 적용한다. 허용된 문서는 본문 WebView에서 열고, 외부 웹·전화·메일 주소는 화면의 링크 처리기로 전달한다.

준비된 문서는 가려져 있어도 USER_BLOCK_CHANGED와 COMPETITION_RECORD_SAVED를 전달받는다. 다른 메시지는 해당 문서가 다시 표시되고 resumed 상태가 될 때까지 대기한다.

게시글 상세는 실제 상하 inset을 viewport 폭 기준 CSS 픽셀로 변환해 `--app-safe-area-inset-top/bottom`에 반영한다. 글 상세에는 도크용 스크롤 여백을 추가하지 않는다.
