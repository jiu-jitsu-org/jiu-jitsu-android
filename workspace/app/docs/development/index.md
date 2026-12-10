# Development

FCM 환경 분리·토큰 수명·알림·클릭 및 기기 검수는 [Android FCM](fcm.md)을 따른다.

## Before Editing

Run from the repository checkout:

```bash
git status --short --branch
```

Preserve unrelated user changes. Read [the documentation map](../index.md), the applicable product/architecture documents, and any active workstream before changing code.

Run Gradle commands from the actual Gradle root, `workspace/`.

## Configuration

- `local.properties`: local-only values such as backend URLs, Kakao configuration, and Google OAuth client id.
- `app/google-services.json`: Firebase Android configuration.
- `gradle/libs.versions.toml`: dependency and plugin versions.
- `build-logic/convention/`: shared Gradle convention plugins.

Never print, commit, or copy secrets, signing material, production Firebase data, or local configuration into documentation.

## Build and Verification Commands

Full debug app build:

```bash
./gradlew :app:assembleDebug --no-daemon
```

The app build requires `app/google-services.json` or a variant-specific file because the Google Services plugin is applied.

Core and feature compile smoke test:

```bash
./gradlew \
  :core:model:compileKotlin \
  :core:data:compileDebugKotlin \
  :core:domain:compileKotlin \
  :core:ui:compileDebugKotlin \
  :feature:login:compileDebugKotlin \
  :feature:nickname:compileDebugKotlin \
  :feature:profile:compileDebugKotlin \
  --no-daemon
```

Module unit tests:

```bash
./gradlew \
  :core:model:test \
  :core:data:testDebugUnitTest \
  :core:domain:test \
  :core:ui:testDebugUnitTest \
  :feature:login:testDebugUnitTest \
  :feature:nickname:testDebugUnitTest \
  :feature:profile:testDebugUnitTest \
  --no-daemon
```

Architecture boundary scan:

```bash
bash scripts/check-architecture.sh
```

Run the narrowest relevant tests first and broaden verification in proportion to risk. If Firebase configuration blocks the app build, run unaffected module tasks and report the limitation.

Screenshot-based verification is canceled by user direction (2026-09-08). Do not add or run
screenshot tests, generate/update reference images, capture screenshots for verification, or perform
image-comparison reviews unless explicitly requested again. Use compilation, focused unit tests,
architecture checks, and non-screenshot interaction checks appropriate to the change.

Build artifacts stay in `app/build/outputs/`; do not create or copy artifacts to `workspace/outputs/`.

## Gradle Rules

- Add dependencies and plugins through `gradle/libs.versions.toml`.
- Use convention plugins for configuration shared by multiple modules.
- Keep one-off configuration in the consuming module.
- Declare feature-specific data/domain dependencies explicitly.
- Use `api` only when a dependency is intentionally part of a module's public contract.
- Prefer a Kotlin/JVM module for `:core:model`.

## Serializable Navigation Destinations

Apply `alias(libs.plugins.kotlin.serialization)` in every module that declares an
`@Serializable` navigation destination. Applying it only in `:app` does not generate serializers
for classes compiled by feature modules. Declare `implementation(libs.kotlinx.serialization)` in
the owning feature rather than relying on a transitive runtime dependency.

`EditNicknameDestination` belongs to `:feature:nickname`; `CompetitionEditorDestination` and
`ProfileCommunityDestination` belong to `:feature:profile`. Both feature modules apply the plugin.
Without it, an APK can compile but throw `Serializer ... is not found` while NavHost registers
the graph, before the user opens the affected screen. For route changes, verify generated
serializers or a serializer lookup in addition to building the APK. After changing compiler-plugin
configuration, use a full build and Android Studio Run/reinstall instead of Apply Changes.

## Color Token Class Names

Use `ColorSemantic.Transparent.Transparent` for transparent semantic colors. Do not add class or
object aliases that differ from another type only by letter case, including nested objects. On a
case-insensitive filesystem, `ColorSemantic.Transparent` and the former `ColorSemantic.TransParent`
both write to the same class-file path. The resulting APK can omit `ColorSemantic$Transparent` and
crash when `ColorComponents.Button.Text` initializes.

[`ColorTokensTest`](../../../core/ui/src/test/kotlin/kr/bjj_oss/ui/theme/ColorTokensTest.kt) checks
case-insensitive uniqueness of semantic/component token classes and initializes transparent component
backgrounds. Run it with `:core:ui:testDebugUnitTest` when changing token groups.

After fixing a class-name collision, remove affected build outputs and rebuild the complete APK:

```bash
./gradlew :core:ui:clean :app:clean :core:ui:testDebugUnitTest :app:assembleDebug --no-build-cache --no-daemon
```

Deploy the rebuilt APK with a full Android Studio Run or `./gradlew :app:installDebug`, and restart the
app before verifying the profile screen. Apply Changes alone does not validate the repaired package.

## Debug Network Inspection

Debug builds attach the OkHttp Profiler interceptor to the clients constructed by
`core:data`'s `NetworkModule`. Install the **OkHttp Profiler** Android Studio plugin to inspect
those requests. The interceptor is guarded by `BuildConfig.DEBUG` because it writes request and
response headers and bodies to Logcat; it must not run in release builds or be used with shared
production logs.

## Coding Rules

- Prefer constructor injection and explicit interfaces over service locators and static module access.
- Prefer existing shared Compose components before adding duplicates.
- Keep theme primitives and shared app components in `:core:ui`. Keep feature-specific UI in its owning feature.
- Keep Route composables responsible for ViewModel state collection and navigation callbacks.
- Keep Screen composables stateless where practical.
- Put user-facing text in resources.
- Follow the [adaptive UI contract](../../../core/ui/docs/development/adaptive-ui.md) for edge-to-edge, insets, IME, screen sizing,
  and accessibility.
- Name continuing reads with `observe...` when they return a stream.
- Do not broaden a feature task into an unrelated full architecture migration.

## Testing Priorities

Add focused tests for behavior changed by the task, especially:

- DTO/entity-to-app-model mapping and nullable API fields.
- Enum mapping, including unknown or newly supported backend values.
- Repository success and failure behavior.
- UseCase stream combination and validation.
- Login existing-user vs new-user branching.
- Nickname validation and duplication-check transitions.
- Profile update command generation.
- ViewModel loading, content, error, and retry state transitions.
- Token refresh and request retry when authentication behavior changes.

Use [the definition of done](definition-of-done.md) before handing off work.

## 공통 WebView

[공통 WebView 개발 지침](../../../core/webview/docs/development/webview.md)을 따른다.

## Firebase Analytics

Debug와 Release는 각각 `app/src/debug/google-services.json`과
`app/src/release/google-services.json`으로 Firebase 앱을 선택한다.
신규 로그인·회원가입 이벤트 이름은 `login_start`, `login_fail`, `sign_up`이며
로그인 제공자는 `method`로 기록한다. GA4의 기존 퍼널은 배포 시 이 이름으로 갱신한다.

이용 통계 설정은 네이티브와 WebView에 공통으로 적용된다. WebView 이벤트는 `BridgeCodec`이 형식(이름 · 키 규칙,
값, 개수, 길이)만 검증하고, 이벤트 이름은 `AppAnalytics`의 사전 하나로 거른다(iOS와 같음). 웹이 이미 있는 이벤트에
꼬리표를 더하는 것은 앱 배포 없이 기록되며, 새 이벤트 **이름**은 웹 배포 전에 사전에 더한다.
`screen_load`의 성공 시점은 `PAGE_READY`다. `load_ms`와 `metric_value`는 숫자로 전송한다(숫자가 아닌 값이 오면 기록을 버리지 않고 문자열로 남긴다).
개발 속성 수신 검증은 `adb shell setprop debug.firebase.analytics.app kr.bjj_oss`를 실행하고
앱을 다시 연 뒤 DebugView에서 진행한다. 검증 후에는 같은 명령의 마지막 인자를 `.none.`으로 바꾼다.

회원 식별에는 서버가 발급한 `analyticsId`를 사용한다. 계정이 바뀌면 기존 프로필 속성을 지우고,
MY 조회 응답은 요청 당시 세션 revision이 일치할 때 적용한다. 가입 경로는 `sign_up.from`에,
대회 기록 성공은 `competition_record_save`에 기록한다. 사용자 정의 화면 조회는
500ms 노출 후 전송하므로 Activity 자동 화면 보고는 비활성화했다.

이벤트 이름 · 값은 iOS(develop `c85aeba`의 `AnalyticsEvent`)와 같은 사전 값을 쓴다. 여러 화면이 같이 쓰는
값 규칙(`error_shown`의 종류 · 코드, `belt_update`의 change, `profile_edit`)은 `core:data`의
`AnalyticsEvents.kt`에 모은다(`error_type` 값은 `ErrorShownType`). 앱 네비게이션 화면 · 도크 버튼 기록은
`NavigationAnalyticsViewModel`이 주입받은 저장소로 남긴다. `profile_view`의 from은 프로필을 연 웹 페이지가 알린
화면으로 정해 목적지 인자(`PublicProfileDestination.from`)로 넘긴다. 화면 조회는 맨 위 화면이 바뀔 때만 남긴다. 위에 뜬 화면(네이티브 화면 ·
로그인 모달 · 다른 탭)이 닫혀 같은 화면이 다시 보이면 `from=back`(탭 전환이면 `tab_bar`)으로 남기고,
확인 · 선택 시트 · 로그인 안내 · 사진 선택처럼 잠깐 가렸다 닫히는 것은 다시 남기지 않는다.
`from=resume`은 화면이 보이는 동안 ON_STOP을 거쳐(백그라운드 복귀) 돌아온 때만 남긴다.

광고 식별자는 쓰지 않는다. 매니페스트에서 `com.google.android.gms.permission.AD_ID`를 빼고
광고 저장 · 광고 사용자 데이터 · 광고 개인화 동의 기본값을 거부로 둔다. Play Console의 광고 ID 신고와
데이터 보안 항목도 이에 맞춘다.

로컬 검증은 `./gradlew :app:assembleDebug :app:assembleRelease testDebugUnitTest`와
`bash scripts/check-architecture.sh`로 수행한다. 실제 수신 검수에서는 개발 속성에서
로그아웃 후 다른 계정으로 로그인했을 때의 사용자 속성, 이용 통계 토글 전후의 이벤트,
WebView 상세 뒤로가기와 백그라운드 복귀 시의 화면 조회 횟수를 확인한다.
