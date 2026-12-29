# `:feature:setting` Agent Guide

This guide applies to everything under `feature/setting/`. It extends the parent
[AGENTS.md](../../../AGENTS.md). Follow the accepted
[module boundaries](../../../app/docs/architecture/module-boundaries.md) and
[adaptive UI contract](../../../core/ui/docs/development/adaptive-ui.md).

## Current Scope

Settings opens from MY. It owns the settings list, notification preferences, utilization statistics, account confirmation and feedback. The app supplies its version, contact/store configuration, login modal, public document viewer and authenticated blocked-users destination. See [product behavior](../../../app/docs/product/index.md#settings).

## Ownership and Structure

- `SettingRoute.kt`: obtain the ViewModel when needed, collect state lifecycle-aware, and connect
  screen events to feature operations and app-provided navigation callbacks.
- `screen/SettingScreen.kt`: render supplied state and emit actions; keep it independent of
  ViewModels, repositories, and navigation controllers.
- `viewmodel/SettingViewModel.kt`: coordinate settings reads and writes and expose immutable UI state.
- `model/SettingUiState.kt`: define feature-owned presentation state when actual behavior requires it.
- `components/SettingItem.kt`: hold settings-specific reusable UI that accepts data, callbacks,
  and a Modifier. Do not add screen-level insets or perform data access here.
- `res/values/strings.xml`: own settings-specific user-visible strings.
- Move components to `:core:ui` only after demonstrated cross-feature reuse. Shared stable app
  models belong in `:core:model`; settings presentation state stays in this feature.

## Navigation and App Integration

- The app owns the root NavHost, main Scaffold, bottom navigation, and system-bar appearance.
- The Settings detail lives within HomeGraph. Its subpages keep Settings below them and hide bottom tabs. AppNavHost hosts the account and notification ViewModels above the entries for post-exit completion.
- Community Guidelines is available to guests and members between marketing consent and utilization statistics. The app resolves the selected document using its configured path and opens the public document viewer.
- Keep authentication and public-document navigation separate. Cross-feature coordination uses callbacks.

## State and Data Boundaries

- Use public `:core:data` repository contracts for simple settings reads and writes when needed.
  Introduce a `:core:domain` UseCase only for reusable composition, validation, or meaningful business
  operations; do not add pass-through UseCases.
- Keep DataStore, preference keys, API services, DTOs, session internals, and repository
  implementations behind the data boundary. Inject repository contracts through constructors.
- Treat repository-observed settings as the source of truth. Model pending changes and failures
  explicitly when persistence is introduced; do not display a failed write as successfully saved.
- Add loading, error, retry, and duplicate-action handling in proportion to the implemented behavior.
- Reuse `jjs.android.feature` for shared Gradle configuration. Add only dependencies actually used;
  the feature uses public data repository contracts.

## Layout

- Apply root `PaddingValues` once in `SettingScreen`, in the shared settings page. Do not also
  apply system-bar padding for the same sides or use fixed bottom-navigation compensation.
- Let the app control system-bar appearance; expose semantic intent through callbacks when needed.
- As content is added, keep menus reachable on compact and landscape windows and at large font
  scales. Follow the shared adaptive UI contract for scrolling, expanded widths, and accessibility.

## Verification

Run from the Gradle root (`workspace/`) for code or integration changes:

```bash
./gradlew :feature:setting:compileDebugKotlin --no-daemon
```

- Run `bash scripts/check-architecture.sh` when imports or Gradle dependencies change.
- Run `./gradlew :app:assembleDebug --no-daemon` for app integration changes when configuration
  is available, and verify settings-tab navigation on a device or emulator when behavior changes.
- Add focused state and persistence tests when those behaviors exist. Do not add tests merely
  to mirror comment-only scaffolding.
- For documentation-only changes, check the diff and relative links; a Gradle build is unnecessary.
- Report implemented behavior and performed verification separately. Record on-device acceptance separately.

## Screenshot Verification Policy

Screenshot-based verification is canceled by user direction. Do not add, run, or update screenshot
tests, reference images, or screenshot captures/reviews unless the user explicitly requests them
again. Use focused compilation, unit tests, and non-screenshot interaction checks as applicable.

## ViewModel 구현

- [NotificationViewModel](../src/main/java/kr/bjj_oss/setting/viewmodel/NotificationViewModel.kt)
- [SettingViewModel](../src/main/java/kr/bjj_oss/setting/viewmodel/SettingViewModel.kt)

알림 설정 저장이 실패하면 응답 시점에 알림 화면이 열려 있는 동안에는 탈퇴와 같은 원인별 안내를 표시한다. 화면을 나온 뒤에는 알림 설정 저장이 실패했다고 안내한다.

탈퇴 실패는 공통 인증 안내를 따른다. 문의 메일을 열 때 앱 메모리의 최근 오류를 읽어 회원과 게스트 모두에게 코드와 시각을 첨부한다.

커뮤니티 활동 알림은 댓글·답글·좋아요를 제어한다. 바로 아래의 밸런스 게임 결과 알림은 투표한 판의 결과 푸시를 독립적으로 제어하며, 꺼도 결과는 알림함에 남는다.
