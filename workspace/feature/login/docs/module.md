# `:feature:login` Agent Guide

This guide applies to everything under `feature/login/`. It extends the repository-root
[`AGENTS.md`](../../../AGENTS.md) and the shared [`:core:ui` guide](../../../core/ui/AGENTS.md).
The root guide and accepted ADRs win if instructions conflict.

## Feature Ownership

시작 로그인에서만 앱이 LoginViewModel.rememberGuestBrowse()를 호출한다. 웹 로그인 닫기에는 적용하지 않는다.

- Own social-login presentation, provider launch coordination, login state, and the signup-agreement
  sheet. Do not absorb nickname entry or profile behavior.
- Use `SnsLoginRepository`/`SessionRepository` public contracts and stable `:core:model` values. Never
  import Retrofit services, DTOs, session data sources, token providers, Hilt network modules, or
  repository implementations.
- Keep provider SDK details at the Android/UI integration boundary. Convert provider output to the
  repository's stable input without leaking SDK types into app models or other features.
- Do not put OAuth client IDs, tokens, provider responses, or personal data in logs, previews, tests,
  resources, or documentation. Read configured secrets only through the established build setup.

## State and Event Flow

- Prefer a Route/Screen split: the Route obtains the ViewModel, collects lifecycle-aware state, and
  handles navigation/provider launchers; the Screen renders immutable state and emits user actions.
- Consolidate touched state toward one immutable login state with explicit idle, in-progress,
  provider/error, existing-user, and signup-required behavior. Do not add another unrelated mutable
  state holder because legacy state is split.
- Treat navigation and provider launches as one-off effects. Do not navigate directly from ordinary
  recomposition or repeat a login exchange after configuration change.
- Disable or serialize provider actions while login is in progress. Preserve provider-specific
  cancellation separately from server/authentication failure when the user experience differs.
- Existing user success starts a durable session before entering signed-in UI. New-user success keeps
  only the temporary signup credential and opens the agreement flow; do not persist it as a completed
  session.
- Required agreements gate continuation. Marketing consent remains optional and must be derived from
  the user's actual selection.
- Render actionable loading/error/retry behavior. Never expose raw exception, HTTP, or provider error
  text directly to users.

로그인 버튼은 Google, Apple, 카카오 표기를 사용하고 최근 로그인 수단에 배지를 표시한다. 가입 약관 시트는 로그인 이력과 관계없이 상단에 40 × 4 dp 손잡이를 표시하고, 제목 바로 아래에 약관 항목을 배치한다.

둘러보기에는 옅은 회색 밑줄을 표시한다. 인증 중 둘러보기와 선택하지 않은 로그인 버튼의 불투명도는 35%이며 최근 로그인 배지는 12sp로 표시한다.

## Adaptive Login UI

Follow the canonical
[Adaptive Compose UI](../../../core/ui/docs/development/adaptive-ui.md) contract. The app
root currently treats the login graph as edge-to-edge; the login background may draw behind bars,
while the screen content owner protects buttons, text, and sheet actions.

- The current bottom-aligned fixed button stack can exceed short or landscape windows. New or touched
  layouts must become vertically scrollable or use responsive spacing so every provider and skip
  action remains reachable in the canonical compact and landscape cases.
- Prefer horizontal `widthIn(max = ...)` plus outer padding on tablets/foldables so login buttons do
  not stretch indefinitely. Do not calculate button widths from the physical display.
- Decorative provider logos use null descriptions when the adjacent button label already names the
  action; otherwise provide a localized, non-duplicative description.
## Tests and Verification

Cover at least:

- Existing-user success versus signup-required branching.
- Required and optional agreement selection, dismiss, and resume behavior.
- Provider cancel, provider failure, backend failure, repeated tap suppression, and retry.
- State/effect behavior across recomposition or recreation.
- Compact, short/landscape, expanded-width, system-bar-present/absent, and long-text/font-scale UI.

Run from the Gradle root (`workspace/`):

```bash
./gradlew :feature:login:testDebugUnitTest :feature:login:compileDebugKotlin --no-daemon
bash scripts/check-architecture.sh
```

Manually verify real provider redirects only with non-production test accounts and without recording
credentials in logs or handoff notes.

## Screenshot Verification Policy

Screenshot-based verification is canceled by user direction. Do not add, run, or update screenshot
tests, reference images, or screenshot captures/reviews unless the user explicitly requests them
again. Use focused compilation, unit tests, and non-screenshot interaction checks as applicable.

## ViewModel 구현

- [LoginViewModel](../src/main/java/kr/bjj_oss/login/LoginViewModel.kt)

로그인 화면은 [SNS 로그인 계약](../../../core/data/docs/architecture/contracts.md#sns-login)에 따라
`SignupRequired`이면 약관 시트를 열고 `SignedIn`이면 계정 복구 여부와 함께 로그인 완료를 전달한다.
세션 저장은 저장소가 담당하며 약관 시트를 취소하면 임시 토큰을 해제한다.

Google 로그인 빌드 시 `workspace/local.properties`에 debug용 `DEV_GOOGLE_OAUTH_WEB_CLIENT_ID`와 release용 `GOOGLE_OAUTH_WEB_CLIENT_ID`를 지정한다. 각 값은 해당 API 환경이 ID 토큰 수신 대상(`aud`)으로 허용한 웹 OAuth 클라이언트 ID여야 한다.

구글 계정 선택 요청에서 `NoCredentialException`이 발생하면 계정을 추가할 수 있는 구글 로그인 화면을 한 번 요청한다.
두 요청은 하나의 로그인 시도로 처리한다. 어느 화면에서든 사용자가 취소하면 토스트 없이 다시 로그인할 수 있다.

SNS 창에서 로그인 화면으로 복귀한 뒤 1초 동안 응답이 없으면 다시 시도할 수 있다. 이전 시도의 취소·실패는 새 시도에 영향을 주지 않는다. 같은 화면에서 먼저 도착한 성공만 서버 로그인으로 이어진다.

SNS 취소는 조용히 닫고, 카카오 필수 동의 거부와 계정 문제는 별도 토스트로 안내한다. 서버 로그인 실패는 공통 인증 안내를 표시하고 문의용 코드를 기록한다.

로그인 모듈은 SocialSessionCleaner를 제공한다. Credential Manager에 세션 종료를 알리고 카카오 토큰이 있으면 SDK 로그아웃을 요청한다.
