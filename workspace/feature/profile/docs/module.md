# `:feature:profile` Agent Guide

This guide applies to everything under `feature/profile/`. It extends the repository-root
[`AGENTS.md`](../../../AGENTS.md) and the shared [`:core:ui` guide](../../../core/ui/AGENTS.md).
The root guide and accepted ADRs win if instructions conflict.

## Feature Ownership

- Own community-profile display/edit screens, profile image selection, academy, belt/stripe, gender,
  weight visibility, competition history, and Jiu-Jitsu style presentation.
- Use `CommunityRepository`, `ImageRepository`, and other public repository contracts with stable
  `:core:model` commands/results. Do not import services, DTOs, DataStore/session internals, Hilt
  network modules, or repository implementations.
- Keep feature screen state and visual selection models here. Move a model to `:core:model` only when
  it represents stable cross-layer application meaning; move a UI component to `:core:ui` only after
  demonstrated cross-feature reuse.
- Reusable business validation/transformation may live in `:core:domain`; simple profile reads and
  writes may call repository contracts directly.

대회 기록 저장 후에는 머리줄과 캐릭터 무대를 패널 전체 폭으로 표시한다. 하단 시트의 제목과 두 버튼은 고정하고, 부문이 많으면 기록 목록만 스크롤한다.

## State and Update Flow

- Prefer one immutable state per screen with explicit loading, empty/content, update-in-progress,
  error, and retry behavior. Do not add more parallel state holders when touching legacy split state.
- Route composables obtain ViewModels, collect state lifecycle-aware, own permission/activity-result
  launchers, and translate one-off navigation. Screen composables render state and emit actions.
- Repository-observed profile state is the source of truth. Do not recreate a mutable profile singleton
  or retain a second account-scoped cache in UI code.
- Build explicit update commands from edited values. Update visible profile state only after success
  unless optimistic behavior and rollback are intentionally implemented.
- Saved-state result keys are navigation contracts. Centralize and type them when touched; consume or
  clear handled results so recomposition does not repeat refresh/update work.
- Keep loading/error behavior local to the operation so one failed edit does not erase already loaded
  profile content. Prevent duplicate uploads and writes.
- Replace touched hard-coded display strings with resources. Rank/style model values map to localized
  text and visual resources in UI-owned code, not in `:core:model`.

새 대회 기록은 프로필 조회가 실패해도 입력할 수 있다. 저장 시 최신 목록에 추가하며, 저장 실패 시 입력값을 유지한다. 수정이나 부문 추가에서는 프로필 조회를 다시 시도할 수 있고, 조회한 목록에 대상이 없을 때만 변경 안내를 표시한다.

## Profile Image and Permission Rules

- Keep camera/gallery launch and Android `Uri` handling at the Route/UI boundary. Send stable upload
  input through the established repository API; do not put `Activity`, launcher, or bitmap state in a
  ViewModel.
- Prefer the system Photo Picker where available. Request legacy media permission only on OS versions
  that actually require it, and request camera permission only for camera capture.
- Use app-owned `FileProvider` URIs and cache files. Never log local paths, upload signatures, image
  authorization, or personal image URLs.
- Decode previews with bounds/sample limits and off the main thread when work can be material. Handle
  cancellation, process recreation, invalid URI, decode failure, upload failure, and retry.
- Deletion must distinguish local preview removal from server-side profile-image deletion; do not
  imply remote deletion until the repository operation succeeds.

## Adaptive Profile UI

Follow the canonical
[Adaptive Compose UI](../../../core/ui/docs/development/adaptive-ui.md) contract. Profile
contains both an edge-to-edge colored header and protected edit/form screens, so preserve that
feature-specific distinction explicitly.

- On the main profile screen, the belt-colored background may extend behind the status bar, but header
  text and actions must start below `WindowInsets.statusBars`/the owned top padding. Painting a
  `StatusBarBackground` during scroll does not inset or protect those controls.
- Edit screens that apply root `padding` must not also apply `systemBarsPadding`. If a design opts into
  edge-to-edge for one region, split the background from inset content and apply only the needed sides.
- Keep system-bar icon contrast coordinated by `:app`; a feature must expose semantic chrome intent or
  background information rather than calling `enableEdgeToEdge` or mutating the Activity window.
- Replace fixed terminal spacers such as bottom-bar compensation with `LazyColumn`/scroll content
  padding derived from the root bottom-bar and navigation insets.
- Profile and edit content must scroll when height is constrained. Primary actions may be pinned only
  when the remaining content still scrolls and the action is IME/navigation-safe.
- Use the composable's constraints for cards and media. Preserve meaningful aspect ratios, apply
  `widthIn(max = ...)` for readable tablet layouts, and avoid stretching profile forms/cards across an
  entire expanded window.
- On foldables/tablets, a bounded single pane is acceptable; introduce a list-detail/two-pane layout
  only with a clear product requirement and named window/posture input.
- Verify draggable/flip cards and wheel pickers under narrow width, landscape height, touch
  exploration, and large font. Do not let gestures make the only path to a selection.
## Tests and Verification

Cover the changed paths, especially:

- Profile loading/content/empty/error/retry and refresh after returning from an edit.
- Update command generation and success/failure state retention for academy, belt/weight, competition,
  and style changes.
- Permission grant/deny, picker/camera cancel, decode failure, upload failure/retry, and process-state
  restoration for image work.
- Compact phone, short landscape, expanded width, status bar present/absent, gesture/three-button
  navigation, IME-visible edit forms, long resources, and large font scale.
- Scroll-transition status-bar background and system-bar icon contrast on each header color.

Run from the Gradle root (`workspace/`):

```bash
./gradlew :feature:profile:testDebugUnitTest :feature:profile:compileDebugKotlin --no-daemon
bash scripts/check-architecture.sh
```

Also run affected `:core:model`, `:core:domain`, or `:core:data` tests when profile contracts or
mapping behavior changes, and manually verify camera/gallery behavior on applicable API levels.

## Screenshot Verification Policy

Screenshot-based verification is canceled by user direction. Do not add, run, or update screenshot
tests, reference images, or screenshot captures/reviews unless the user explicitly requests them
again. Use focused compilation, unit tests, and non-screenshot interaction checks as applicable.

## 분석 기준

- 최애 포지션·기술·서브미션 저장 성공 시 `profile_edit.action`은 진입 경로로 정한다. [내 스타일 등록하기]에서는 이전 단계로 돌아가 다시 저장해도 `add`, MY 개별 카드에서는 첫 저장도 `edit`이다.

- 마이 스타일 단계 ↔ section은 [`MyStyleSection`](../src/main/java/kr/bjj_oss/profile/model/MyStyleSection.kt) 한 곳에서 정한다(편집 화면 · ViewModel). 앱의 화면 기록은 화면이 첫 프레임부터 알리는 `onSectionChanged` 값만 쓴다.
- `PublicProfileDestination.from`은 `profile_view`의 from 사전 값이다. 프로필을 연 화면에서 앱이 정해 넘긴다.
- 승급 축하(`BeltPromotion`)는 `:core:model` `BeltChange` 기준을 쓴다(분석 `belt_update`와 같음).

## 공개 프로필 신고 · 차단

- 신고 · 차단 결과 안내는 [`PublicProfileOutcome`](../src/main/java/kr/bjj_oss/profile/viewmodel/PublicProfileOutcome.kt) 한 곳에서 정한다(iOS `UserProfileFeature`와 같은 분기).
- 신고 성공 뒤 차단하지 않은 회원(`isBlocked == false`)이면 차단을 한 번 묻는다. 차단 여부를 모르면(null) 묻지 않는다. `U0008`(이미 신고)은 실패가 아닌 안내다.
- 대회 기록 줄은 MY와 같은 [`CompetitionGroupRow`](../src/main/java/kr/bjj_oss/profile/components/CompetitionRows.kt)를 읽기 전용(`onEntry = null`)으로 쓴다.

## ViewModel 구현

- [ModifyAcademyViewModel](../src/main/java/kr/bjj_oss/profile/viewmodel/ModifyAcademyViewModel.kt)
- [ModifyCompetitionViewModel](../src/main/java/kr/bjj_oss/profile/viewmodel/ModifyCompetitionViewModel.kt)
- [ModifyMyStyleViewModel](../src/main/java/kr/bjj_oss/profile/viewmodel/ModifyMyStyleViewModel.kt)
- [ProfileViewModel](../src/main/java/kr/bjj_oss/profile/viewmodel/ProfileViewModel.kt)
- [PublicProfileViewModel](../src/main/java/kr/bjj_oss/profile/viewmodel/PublicProfileViewModel.kt)

## 관련 문서

- [MY profile](product/my-profile.md)
- [MY 프로필 최애 기술 카드 · Android 작업 준비](workstreams/MyProfileStyle.md)
- [최애 스타일 설정 화면 Android 이식 준비](workstreams/MyStyleSetting.md)

## 대회 기록 입력

대회 기록 입력에서 대회명 추천만 스크롤한다. 체급 옵션을 켜면 숫자를 보관하고 칸에는 대시를 표시한다. 저장 중에는 입력과 재제출을 막으며, 저장 실패 토스트를 표시한 뒤 같은 단계에서 재시도할 수 있다. 삭제된 기록 안내는 폼에 남는다.

MY와 공개 프로필은 대회 기록 행을 공유한다. 대회명은 한 줄로 표시하며 고정 여부는 글자 굵기와 접근성 설명으로 구분한다. 벨트가 없으면 막대 자리만 남기고, 입력된 벨트는 색상과 접근성 이름으로 표시한다.

대회 기록 시트의 작업 행은 누르는 동안만 회색으로 표시한다. 부문 수정과 추가에는 오른쪽 꺾쇠를 붙이고, 취소는 목록 아래의 회색 버튼으로 표시한다. 공개 프로필에서 벨트 등록을 제안할 때는 질문이 시트 제목을 맡고, MY에서 직접 벨트를 편집할 때는 선택기의 ‘벨트’ 제목을 표시한다.
