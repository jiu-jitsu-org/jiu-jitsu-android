# Product

## Product Scope

This repository contains a native Android client for a Jiu-Jitsu profile and community experience. The product description below is limited to behavior evidenced by the current code. New requirements must be documented before implementation when they materially change a user journey.

## Current User Journeys

### Startup and session

- Start from a splash/bootstrap flow.
- Check the installed version against the bootstrap policy while restoring the session. A failed check or a three-second timeout allows startup to continue.
- Below the minimum version, show a required update at the app root. Back exits the task. Recheck on foreground entry after six hours and on process restoration.
- Below the latest supported release, offer an optional update on ordinary launches. Push and link entries skip it. Choosing Later suppresses the same release on subsequent launches.
- Restore locally stored login/session information when available.
- Route the user to authentication or the signed-in experience.
- Show the Belt Crowd greeting on successful startup auto-login, then reveal the home screen.
  When system animations are disabled, enter home immediately.

### Authentication and signup

- Select Kakao or Google. Both use the same [SNS login contract](../../../core/data/docs/architecture/contracts.md#sns-login).
- Show the Belt Crowd scene on the standalone login screen. Adapt its layout to the current window and
  any separating fold while keeping the login actions reachable. [Belt Crowd implementation](../../../core/ui/docs/workstreams/belt-crowd.md)
- Authenticate with the provider and exchange provider information with the backend.
- Distinguish an existing user from a user who must complete signup.
- Collect signup agreements and a nickname.
- Service, privacy, and marketing agreement detail arrows pass a shared policy type to a full-screen
  WebView above the retained agreement sheet. Service uses the configured frontend's service terms;
  privacy and marketing use their respective BuildConfig policy URLs. System bars remain clear, and a bottom-center floating
  Close button or system Back returns to the same selections. Reading does not grant consent.
  Scrollable document-end space accounts for the measured floating button height; loading, retry,
  and missing-configuration states keep Close available.
- Check nickname availability before signup completion.

### Profile

- Display member/guest MY with belt-colored header, editable avatar/nickname/academy, belt card,
  community activity, grouped competition records, and favorite style cards.
- Edit belt/stripe separately from legacy weight/gender. Preserve other profile fields on save.
- Check then save nicknames, save favorite styles in individual steps, and retain drafts on failure.
- Add/edit/delete competition divisions; pin up to three groups and save/cancel order drafts.
- Crop and upload avatars, delete server images, and submit uncropped owner-verification documents.
- Bound and scroll content for phones, short windows, tablets/foldables, large fonts, and the IME.

See [MY profile behavior and verification](../../../feature/profile/docs/product/my-profile.md). Device/UI tests are reserved for the user.

### Main navigation

- Main tabs are Home / Competition / MY (`홈` / `대회` / `MY`), rendered as a floating capsule over content.
- Home and Competition use a translucent dock over their WebViews. MY uses the native backdrop.
- Competition opens `/competition` through the shared WebView bridge. The list header shows 대회 and, for signed-in users, the same inbox and unread indicator as Home.
- Tab changes retain both live WebViews and the MY scroll state. Reselecting either web tab scrolls
  its own document to the top. Guest MY entry remains allowed.
- Scrolling down hides the dock. Scrolling up by 8dp or reaching the top 44dp shows it again.
  Both web tabs offer a scroll-to-top action past 400dp. Detail screens, login, and an active web
  sheet hide the dock.
- Content-end reservation remains stable while the dock slides. Android system navigation regions
  stay protected; compact widths and large text adapt the dock dimensions.

See [Android floating dock implementation and verification](../workstreams/bottom-navigation.md).

### Device registration

- Register the current installation's FCM token for a signed-in account when OS/channel notifications are enabled.
- Display foreground/data-only push notifications; handle SDK background notification clicks through the same parser.
- Open supported community, balance, and competition details in the retained home WebView stack after startup.
- Clear server/device registration on logout, persist failed SDK deletion, and retry through WorkManager.
- Show the server's unread state as a dot on the home notification bell.

See [Android FCM behavior and verification](../development/fcm.md). Real delivery and backend/web integration require device acceptance testing.

## Current Product Gaps

The following gaps are visible in the current implementation and are not completed requirements:

- Apple login is represented but not implemented.

Architecture-only migration work is tracked separately in [the NIA migration workstream](../workstreams/nia-architecture-migration.md).

## Adding or Changing Product Requirements

Document material feature work using the following minimum structure:

1. Problem and intended user.
2. User-visible behavior and primary journey.
3. Loading, empty, success, error, retry, and offline behavior.
4. Authentication, privacy, and permission implications.
5. Analytics or operational signals, if required.
6. Acceptance criteria.
7. Explicit non-goals.

Do not infer backend capability, business policy, or release commitment from placeholder UI or partially implemented code.

## Product Completion

A user-facing change is complete only when its acceptance criteria are met and the applicable checks in the [definition of done](../development/definition-of-done.md) pass.

## 커뮤니티 웹 화면

홈 첫 탭은 Next 피드를 표시한다. 루트에는 스크롤되지 않는 네이티브 상단 바를 두고
피드/카테고리 탭과 알림/검색/프로필 아이콘을 표시한다. 웹 본문만 스크롤한다.
카테고리는 앱의 상대 경로 설정을 사용하며 미설정/미허용 주소는 비활성화한다.
알림과 프로필 아이콘은 각각 알림 웹 화면과 내 커뮤니티 웹 화면을 자식 WebView로 연다.
이는 네이티브 알림 수신 설정이나 하단 MY 탭 이동과 별도다. 목적지 설정이 유효하지 않으면 해당 아이콘은 비활성화한다.
검색 아이콘 목적지는 TODO다. 자식 복귀 시 기존 루트 WebView를 다시 표시한다.
서브뷰에는 네이티브 상단 바/빈 헤더 영역 없이 WebView를 표시한다.
MainTabHost는 홈과 대회 탭의 WebView를 분리하고 탭 전환 시 열린 목록을 보존한다.
 상세/작성은 목록을 보존한 전체 화면 WebView로 열고,
로그인/가입·확인창·신고 선택·사진 선택·공유는 네이티브 UI와 연결한다.
설정 누락/세션 준비 실패/문서 오류는 안내와 재시도를 제공한다. 회전 후 웹 초안/선택 사진은
복원하지 않는다. 실제 배포 검수와 웹 측 출시 조건은 [작업 계획](../../../core/webview/docs/workstreams/shared-webview.md)을 따른다.

## Settings

MY opens a native settings detail. Guests can read notices and policies, contact support, manage device-local analytics, check the installed version and open the login modal. When the server reports a newer version, the whole version row opens the Play Store and shows a small update label instead of a chevron. Signed-in accounts also have notification preferences, blocked users, logout and withdrawal. The current provider appears when saved with the session. While logout or withdrawal is running, a dim with a progress indicator blocks the screen and Back until it finishes or fails.

Public documents have a separate WebView with retry and close. Blocked users use the authenticated community subview. Notification edits load from the server, debounce for 300 ms and finish after leaving the screen. OS delivery permission is independent. A confirmed competition alert opt-in can prompt for device notifications. Analytics preferences are restored at startup and gate both native and bridged events.

Android supports withdrawal with a bodyless DELETE for its supported login providers. Apple reauthentication is unavailable in the Android login implementation. An identified Apple account receives an explanation and no DELETE is sent. After a completed withdrawal the login screen no longer marks the withdrawn provider as the recent login; logout keeps that hint.

See the settings acceptance scenarios (`settings/README.md`, external handoff) and API contract (`settings/API.md`, external handoff). Runtime and visual acceptance on device are pending.


### Android 대회 기록

MY의 대회 추가와 웹 상세의 ‘내 기록에 남기기’는 결과 → 대회명 → 연도 → 부문 순서로 진행한다. 기존 대회의 부문 추가는 결과와 부문만 입력한다. 추가 저장에 성공하면 완료 화면에서 같은 대회에 부문을 이어 붙일 수 있다. 수정·삭제는 입력 화면을 닫은 뒤 결과를 알린다. 상세 웹에서 시작한 기록은 저장 성공 시 최초 대회 ID를 열린 웹 세션에 전달한다.
