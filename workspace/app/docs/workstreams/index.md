# Workstreams

Workstream documents track large, multi-change efforts that cannot be safely completed in one task. They record scope, sequencing, temporary exceptions, and completion criteria.

## Active

| Workstream | Status | Goal |
| --- | --- | --- |
| [NIA architecture migration](nia-architecture-migration.md) | Active | Align module and public type boundaries with Now in Android |
| [Belt Crowd](../../../core/ui/docs/workstreams/belt-crowd.md) | 구현 반영 · 검증 대기 | 로그인·시작 인사 장면 및 폴더블 대응 |

## Workstream Rules

- Keep feature backlogs out of this directory unless they span multiple coordinated changes.
- Update status and completed milestones in the same change that reaches them.
- Record blockers and scope changes explicitly.
- When complete, mark the workstream complete and link the resulting ADRs and final architecture documents.


- [공통 WebView 도입](../../../core/webview/docs/workstreams/shared-webview.md): Active — Android 구현과 웹 공동 검수.

## 구현 반영 / 검증 대기

- [OPEN_SUBVIEW 네이티브 상단 바](../../../feature/web/docs/workstreams/web-subview-native-chrome.md): 코드 반영 — 기존 부모 보존 스택 확장, 네이티브 상단 바와 뒤로가기 정책. 사용자 요청에 따라 테스트·작업 검토 미실행.

- [FCM 수신·알림·클릭](fcm-push.md): Android 구현/단위 검증 완료, 실제 발송·기기 연동 검증 대기.

- [Bottom Navigation floating dock](bottom-navigation.md): Android 구현 반영, 검증 결과와 플랫폼 차이 기록.

- [Home WebView 글래스 원복·대안 조사](home-webview-glass-alternatives.md): 글래스용 웹 캡처 제거 완료, 시스템 Window 블러/CSS 배경판 등 조사.
