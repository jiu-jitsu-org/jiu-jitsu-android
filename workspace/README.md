# JiuJitsuPjt Android

This directory is the Android Gradle project root for the Jiu-Jitsu application.

## Project Snapshot

- Kotlin and Jetpack Compose
- Material 3
- Hilt and KSP
- Retrofit, OkHttp, and Moshi
- Preferences DataStore with Android Keystore encryption
- Navigation Compose
- Gradle Kotlin DSL, version catalog, and included `build-logic`

## Documentation

Start with [`app/docs/index.md`](app/docs/index.md).

- Product scope: [`app/docs/product/`](app/docs/product/index.md)
- Architecture and contracts: [`app/docs/architecture/`](app/docs/architecture/index.md)
- Architecture decisions: [`app/docs/architecture/decisions/`](app/docs/architecture/decisions/index.md)
- Development and verification: [`app/docs/development/`](app/docs/development/index.md)
- Release and incident response: [`app/docs/operations/`](app/docs/operations/index.md)
- Active migrations: [`app/docs/workstreams/`](app/docs/workstreams/index.md)

Repository working rules are in [`AGENTS.md`](AGENTS.md).

## Quick Build

```bash
./gradlew :app:assembleDebug --no-daemon
```

The app build requires `app/google-services.json` or a variant-specific Google Services configuration. See [Development](app/docs/development/index.md) for module-level verification commands and [Operations](app/docs/operations/index.md) for release constraints.

For Android Studio Run/Debug, select **app - MainActivity**. See the [repository README](../README.md#android-studio-앱-실행-및-아이콘-테스트) for setup and launcher verification.

공통 WebView의 [상세 분석·작업 계획](core/webview/docs/workstreams/shared-webview.md)과 [개발 지침](core/webview/docs/development/webview.md)을 참고하세요.
