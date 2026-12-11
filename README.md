# JIU JITSU Android

JiuJitsu Android 프로젝트는 Kotlin, Jetpack Compose, Hilt, Retrofit, DataStore 기반의 멀티모듈 Android 애플리케이션입니다.

실제 Gradle 프로젝트 루트는 `workspace/`입니다. 최상위 디렉터리는 프로젝트 문서와 Android workspace를 감싸는 저장소 루트 역할을 합니다.

## 개발 환경

- Android Studio: Narwhal Feature Drop 2025.1.2 Patch 2 기준
- Android Gradle Plugin: 8.12.2
- Gradle Wrapper: 8.13
- Kotlin: 2.1.10
- Java target: 17
- compileSdk / targetSdk: 36
- minSdk: 26

## 프로젝트 구조

```text
workspace/
├── app/                 # 앱 진입, root navigation, chrome, 네이티브 로그인 조합
├── build-logic/         # 공통 Gradle convention
├── core/
│   ├── model/           # Kotlin/JVM 앱 모델
│   ├── data/            # Repository 계약/구현, API, 암호화 세션, 공통 갱신, 웹 쿠키
│   ├── domain/          # 재사용 검증/비즈니스 변환
│   ├── ui/              # 공통 Compose UI/디자인 시스템
│   └── webview/         # 공통 WebView 런타임, URL 정책, 브리지/문서 수명
└── feature/
    ├── login/           # 소셜 로그인
    ├── nickname/        # 닉네임/가입
    ├── profile/         # 프로필
    ├── setting/         # 설정 및 알림
    ├── competition/     # 대회 탭 목적지
    └── web/             # 웹 화면 스택, 인증 조합, dialog/sheet/chooser/share
```

현재 구조는 **Now in Android 방식**을 따른다. Repository 계약은 `:core:data`에 있고,
상위 계층은 안정된 앱 모델과 Repository API를 사용한다. 단순 읽기/쓰기에 pass-through
UseCase를 추가하지 않는다. `:core:ui`와 `:core:webview`는 data에 의존하지 않는다.

정본은 [문서 지도](workspace/app/docs/index.md), [모듈 경계](workspace/app/docs/architecture/module-boundaries.md),
[공통 웹뷰 분석·계획](workspace/core/webview/docs/workstreams/shared-webview.md),
[웹뷰 개발 지침](workspace/core/webview/docs/development/webview.md)이다.

## 주요 기술

- UI: Jetpack Compose, Material 3, Navigation Compose, custom design system
- DI: Hilt, KSP
- Network: Retrofit, OkHttp, Moshi
- Local storage: DataStore + Android Keystore 기반 암호화
- Auth: Kakao SDK, Android Credentials API, Google ID
- Push: Firebase Messaging 도입 중
- Build: Gradle Kotlin DSL, Version Catalog, included build `build-logic`, type-safe project accessors

## 빌드 및 검증

```bash
cd workspace
./gradlew :app:assembleDebug --no-daemon
```

앱 빌드에는 Firebase 설정이 필요하다. `app/google-services.json` 또는 variant별 파일을 사용한다.
웹뷰 검증 명령과 현재 결과는 [웹뷰 작업 계획](workspace/core/webview/docs/workstreams/shared-webview.md)에 기록한다.

```bash
cd workspace
./gradlew :core:webview:testDebugUnitTest :core:data:testDebugUnitTest :feature:web:compileDebugKotlin --no-daemon
bash scripts/check-architecture.sh
```

미완료 제품 기능과 웹 공동 검수 조건은 [제품 문서](workspace/app/docs/product/index.md)를 참조한다.

### Android Studio 앱 실행 및 아이콘 테스트

일반 개발과 디버깅에는 공유 실행 설정 [**app - MainActivity**](workspace/.run/app-MainActivity.run.xml)를 사용한다. 띠 아이콘이 적용되면 앱은 기본 런처 별칭 `kr.bjj_oss.launcher.Default`를 비활성화한다. 이 상태에서 기본 `app` 설정으로 Run하면 덮어 설치가 끝나도 해당 별칭을 여는 단계에서 `Activity class … launcher.Default … does not exist` 오류가 날 수 있다. **app - MainActivity**는 현재 아이콘과 상관없이 `kr.bjj_oss.MainActivity`를 직접 실행한다.

1. Android Studio에서 Gradle 루트인 `workspace/`를 열고 Gradle Sync를 완료한다.
2. 상단 실행 구성에서 **app - MainActivity**를 선택하고, 기기를 고른 뒤 **Run** 또는 **Debug**를 누른다.
3. 목록에 설정이 없으면 공유 XML이 있는지 확인한다. 수동 설정이 필요하면 **Run → Edit Configurations**에서 `app` 모듈용 **Android App** 구성을 만들고, **Launch**를 **Specified Activity**, Activity를 `kr.bjj_oss.MainActivity`로 지정한다. **Clear app storage**는 꺼 둔다. [Android Studio 실행 설정 공식 문서](https://developer.android.com/studio/run/rundebugconfig)

아이콘 변경과 재빌드를 함께 검증할 때는 다음 순서로 진행한다.

1. 마이페이지에서 띠를 변경하고 홈 화면으로 나간다. 앱이 백그라운드로 이동한 뒤 띠 아이콘이 표시될 때까지 기다린다.
2. 앱을 삭제하거나 데이터를 지우지 않은 상태에서 **app - MainActivity**로 다시 Run한다. 덮어 설치 후 앱이 열리고 띠 아이콘이 유지되는지 확인한다.
3. 홈 화면이나 앱 서랍에서 변경된 아이콘을 눌러 실행한다. 이 단계에서 `LauncherEntryActivity`를 거치는 실제 사용자 진입 경로를 확인한다.

복구 정책의 단위 테스트는 `workspace/`에서 `./gradlew :app:testDebugUnitTest --tests kr.bjj_oss.LauncherIconRecoveryTest`로 실행한다. Google Play 내부 테스트 절차와 운영 판단은 [앱 아이콘 변경 및 운영 검토](workspace/app/docs/operations/launcher-icon-review.md)를 참조한다.

## 브랜치 전략

GitHub Flow를 기본으로 사용합니다.

```text
main
├── develop
└── feature/*
├── hotfix/*
└── release/*
```

## 커밋 컨벤션

Conventional Commits 형식을 사용합니다.

```text
<type>(scope): <description>

feat(auth): 소셜 로그인 구현
fix(profile): 대회 결과 매핑 오류 수정
docs(readme): 프로젝트 구조 문서 최신화
refactor(network): 토큰 인터셉터 구조 개선
test(nickname): 닉네임 검증 테스트 추가
chore(deps): Firebase Messaging 의존성 추가
```
