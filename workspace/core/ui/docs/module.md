# `:core:ui` Agent Guide

This guide applies to everything under `core/ui/`. It extends the repository-root
[`AGENTS.md`](../../../AGENTS.md); the root guide and accepted ADRs win if instructions conflict.

## Purpose and Boundary

- Own app-specific reusable Compose UI shared by multiple features, shared async UI contracts, and
  model-to-visual mappings that are genuinely cross-feature.
- The current theme and generic primitives live here only until `:core:designsystem` is justified and
  introduced. Keep new generic tokens/primitives separable from app-model-aware composites.
- Do not depend on `:core:data`, `:core:domain`, `:app`, or feature modules. Shared UI may depend on
  stable `:core:model` types only when the component is intentionally app-specific.
- Do not move feature-only components, form state, navigation side effects, or feature `UiState` here
  to avoid duplication without demonstrated reuse.
- Route definitions centralized here are migration debt. Do not add a new feature destination here
  when the owning feature can expose its navigation API and `:app` can compose it.

## Compose API Rules

- Reusable composables accept `modifier: Modifier = Modifier` and apply it once to their outermost
  meaningful node. Callers own placement; components own internal spacing.
- Prefer stateless parameters and event callbacks. Do not acquire feature ViewModels, NavControllers,
  activities, or repositories inside shared leaf components.
- Do not force `fillMaxSize`, system-bar padding, or screen background from a leaf component unless
  that behavior is the documented component contract.
- Use resource-backed user-facing text and meaningful semantics/content descriptions. Keep decorative
  images `contentDescription = null`.
- Use at least 48 dp effective touch targets for interactive controls. Prefer `heightIn(min = ...)`
  over a fixed height when localized or scaled text can grow.
- Fixed `dp` is acceptable for icons, strokes, and intentional minimum control sizes. Do not use a
  fixed page height, device-width arithmetic, or spacer compensation for a particular screenshot.
- Preserve the caller's modifier order intentionally: decide whether background draws behind insets
  before adding padding, clipping, or click handling.

## Adaptive UI Ownership

Follow the canonical
[Adaptive Compose UI](development/adaptive-ui.md) contract for
edge-to-edge, inset ownership, status-bar height, adaptive constraints, IME, accessibility, and the
320/360/600 dp, landscape, and font-scale layout cases.

This module additionally owns:

- Shared multi-preview annotations in `ui/tooling/AdaptivePreviews.kt`. Change the canonical matrix
  only together with the development document.
- Runtime inset helpers. `StatusBarBackground` remains decoration only; do not turn it into a hidden
  screen-level padding owner.
Run from the Gradle root (`workspace/`):

```bash
./gradlew :core:ui:testDebugUnitTest :core:ui:compileDebugKotlin --no-daemon
bash scripts/check-architecture.sh
```

Compile at least one affected feature consumer when changing a shared composable API.

## Screenshot Verification Policy

Screenshot-based verification is canceled by user direction. Do not add, run, or update screenshot
tests, reference images, or screenshot captures/reviews unless the user explicitly requests them
again. Use focused compilation, unit tests, and non-screenshot interaction checks as applicable.

## 화면 기록

[`ScreenExposure`](../src/main/java/kr/bjj_oss/ui/ScreenExposure.kt)는 화면이 500ms 보이면 `screen_view` 기록을 호출자에게 넘긴다.
같은 화면을 `from=resume`으로 다시 넘기는 것은 보이는 동안 ON_STOP을 거쳐(백그라운드 복귀) 돌아온 때뿐이다(`rememberStopCount`).
권한 창 · 공유 시트처럼 ON_PAUSE만 있었으면 다시 넘기지 않는다. 기록 자체와 값 규칙은 호출하는 모듈 몫이다
([Firebase Analytics 개발 문서](../../../app/docs/development/index.md)).

## 관련 문서

- [Adaptive Compose UI](development/adaptive-ui.md)
- [Belt Crowd Android 구현](workstreams/belt-crowd.md)

인증 실패 안내는 `AppError.authFailureNotice()`에서 고른다. 서버 원문은 U0004·U0005에서만 표시한다.

## 대회 기록 입력

VerticalWheelPicker의 expandDragArea를 켜면 호출자가 제공한 영역 전체에서 같은 목록을 끌 수 있다. 가운데 선택 가이드와 보이는 칸은 itemWidth와 visibleCount로 정한다.

## 앱 알럿

확인창은 `AppAlertDialog`를 사용한다. 제목은 Title2(20sp 세미볼드), 본문은 Body M(16sp)이다. 버튼은 같은 폭과 최소 높이 51dp를 사용하고 삭제·차단은 빨간색으로 표시한다. 바깥 터치는 항상 무시하며, 시스템 뒤로가기와 버튼이 수행할 동작은 호출 화면에서 지정한다.
