# API and Storage Contracts

This document is an inventory and navigation aid, not a replacement for backend OpenAPI documentation. Retrofit interfaces and DTOs are the current executable API contract. Update this inventory whenever an endpoint, authentication rule, payload family, or persisted key changes.

## API Configuration

- Backend base URL: supplied through BuildConfig from local project configuration.
- Endpoint constants: [`NetworkConfig.kt`](../../src/main/java/kr/bjj_oss/data/utils/NetworkConfig.kt)
- Retrofit/OkHttp configuration: [`NetworkModule.kt`](../../src/main/java/kr/bjj_oss/data/module/NetworkModule.kt)
- Service bindings and authenticated/unauthenticated clients: [`ApiModule.kt`](../../src/main/java/kr/bjj_oss/data/module/ApiModule.kt)
- Stable repository result and app models: [`core/model`](../../../model)
- Request DTOs: `core/data/src/main/java/kr/bjj_oss/data/model/dto/request/`
- Response DTOs: `core/data/src/main/java/kr/bjj_oss/data/model/dto/response/`

Do not place real base URLs, OAuth secrets, Firebase configuration, or signing material in this document.

## Backend Endpoint Inventory

| Method | Path | Authentication | Retrofit source | Purpose |
| --- | --- | --- | --- | --- |
| GET | `api/bootstrap/info?osName=ANDROID` | No | `BootStrapService` | Bootstrap and app-version information |
| POST | `api/auth/sns-login` | No | `LoginService` | Exchange social-login data for application login/signup state |
| POST | `api/auth/refresh` | Refresh token | `TokenRefreshInterceptor` | Refresh access and refresh tokens after expiration |
| GET | `api/user/profile` | Bearer token | `UserService` | Read the user profile |
| PUT | `api/user/profile` | Bearer token | `UserService` | Update basic user profile |
| PUT | `api/user/profile/image?imageFileId=...` | Bearer token | `UserService` | Apply a registered profile image |
| POST | `api/user` | Bearer-token client currently used | `UserService` | Complete signup |
| GET | `api/user/check/nickname?nickname=...` | Bearer-token client currently used | `UserService` | Check nickname availability |
| POST | `api/user/appInfo` | Bearer token | `PushRegistrationRemote` | Register device/application information (credential-only client) |
| GET | `api/community/profile` | Bearer token | `CommunityService` | Read the community profile |
| POST | `api/community/profile` | Bearer token | `CommunityService` | Update a named profile section; nested competitions replace the full list |
| GET | `api/competitions/autocomplete?keyword=...` | Bearer token | `CommunityService` | Tournament autocomplete (registered tournaments, up to 20) |
| PUT | `api/user/profile/nickname?nickname=...` | Bearer token | `UserService` | Save a checked nickname |
| PUT | `api/user/owner?imageFileId=...` | Bearer token | `UserService` | Submit an owner-verification image |
| DELETE | `api/image/{id}` | Bearer token | `ImageService` | Delete a profile image; successful body may be empty |
| GET | `api/image/auth` | Bearer token | `ImageService` | Obtain ImageKit upload authorization |
| POST | `api/image` | Bearer token | `ImageService` | Register uploaded image metadata |

The external ImageKit upload uses `POST https://upload.imagekit.io/api/v1/files/upload` through `ImageKitService`.

Authentication assignments above describe the Retrofit client currently provided by `ApiModule`. Confirm backend policy before changing a service between authenticated and unauthenticated clients.

## Token Behavior

- Authenticated requests add an `Authorization: Bearer <token>` header.
- An empty credential is omitted rather than sent as `Authorization: Bearer `.
- Authenticated requests including profile reads refresh once on HTTP 401 or HTTP 403 with A0003. A profile response alone never clears credentials.
- Startup uses the same rotation gate as WebView and REST. Once sent, a rotation completes token storage even if its caller is cancelled. Missing refresh credentials or refresh error A0002/A0003/A0009/U0002/U0018 (permanent ban) require reauthentication. Other failures, including an incomplete 2xx token pair, preserve credentials for manual retry.
- `TokenRefreshCoordinator` serializes REST/WebView refresh attempts, reuses a token refreshed by another request, and commits only to the same session revision. For startup or a delegated WebView refresh of the current token, a successfully committed rotation may be reused for less than 30 seconds when its session revision and stored access token still match and its JWT expiry is in the future. `TokenRefreshInterceptor` retries each original REST request at most once.
- `SessionRepository` is the public session boundary used by app and feature ViewModels.
- Starting or clearing a session also clears repository-owned user profile memory so one account's profile cannot flash for the next account.
- Access and refresh tokens are encrypted through `SecurePreferences`; `AccessTokenProvider` is the injected in-memory view used by synchronous OkHttp header interception.
- A new user's temporary sign-up token stays memory-only until sign-up returns a durable access/refresh pair.
- General network timeouts are 30 seconds. NetworkModule clients use the debug-only profiler; the dedicated refresh and WebView session clients never profile credentials, never redirect, and have an 8-second call timeout.

## Local Storage

The Boolean DataStore key `jjp_guest_browse` defaults to false. Only an explicit startup skip sets it. Writing a session token removes it in the same transaction.

Current local persistence uses Preferences DataStore plus Android Keystore AES/GCM encryption. There is no Room database in the current module graph.

| Preference key | Stored value | Sensitivity |
| --- | --- | --- |
| `jjp_user_token` | Access token | Secret |
| `jjp_user_refresh_token` | Refresh token | Secret |
| `jjp_user_nick_name` | User nickname | Personal data |
| `jjp_user_profile_img` | Profile image reference/URL | Personal data |

The separate `profile_hints` DataStore keeps the non-sensitive `favoriteStyleCardsOpened`
boolean across sessions. Opening a stacked deck sets it. It suppresses the introductory motion
for every profile on the device. Each navigation entry keeps its own current deck position.

The separate `app_update` DataStore keeps the string `dismissed_recommended`: the latest version
whose recommended-update prompt was answered with "later" (`BootStrapRepository`). It survives
logout and is included in backup. A read failure returns null (the prompt shows again) and a write
failure is ignored for that launch.

Canonical implementation:

- [`PreferencesDatastore.kt`](../../src/main/java/kr/bjj_oss/data/datastore/PreferencesDatastore.kt)
- [`SecureCrypto.kt`](../../src/main/java/kr/bjj_oss/data/utils/SecureCrypto.kt)
- [`SessionLocalDataSource.kt`](../../src/main/java/kr/bjj_oss/data/session/SessionLocalDataSource.kt)

## Contract Change Checklist

When changing an API or persisted value:

1. Update the service and request/response DTOs.
2. Update repository mapping so upper layers still receive stable app models.
3. Preserve backward compatibility or document the required migration.
4. Add tests for nullable fields, enum values, error envelopes, and auth behavior affected by the change.
5. Update this inventory.
6. Record an ADR if the change alters an architectural boundary rather than only an endpoint.

## WebView BFF session

`WebSessionRepository` prepares the frontend `POST /api/auth/session` with raw accessToken and validates
HTTP 200 + success + authenticated. Host-only HttpOnly session cookies are applied through
CookieManager callbacks before navigation. Anonymous entry expires only oss_session at path /.
Web frontend configuration uses separate debug/release origin settings, independent of API base URLs.
JWT exp is an advisory refresh trigger; opaque tokens remain subject to protected API validation.

The 11 incoming / 7 outgoing bridge types are defined in `core:webview/BridgeMessages.kt` and
the handoff (`workspace/TO_ANDROID_DEV.md`). The native refresh budget is 8 seconds within the web's
15-second recovery window; the web BFF POST still needs time after native delivery. Transient network
failure sends AUTH_SESSION_EXPIRED to the waiting web document but preserves encrypted native tokens
for a later retry. This current policy must be confirmed with the backend/product before release.
Session changes increment revision; no refreshToken crosses the bridge. Cookie state and web-memory
state are distinct. Web session POST/DELETE races remain a coordinated web release requirement.


## MY profile contracts (2026-11-10)

Belt/stripe editing sends `profileRequestType: BELT`. `BELT_WEIGHT` remains a legacy enum value for
older callers. The repository fills untouched profile fields from its current snapshot; style edits
preserve best values. The edited favorite key explicitly serializes null to request clearing; other
null keys retain omission. Academy deletion sends `academyName: ""`.

Header edits use `profileRequestType: BACKGROUND_PATTERN` and `backgroundPattern`.
The accepted values are `BIG_BELT` (plain), `OSS_HAND`, `BELT_TIP`, and `WRAP`.
Android retains the raw response for save comparisons and displays OSS hands for missing or
unrecognized values. The Android client has no earlier locally stored pattern to migrate.
The community read preserves the distinction between a missing academy name and an empty string.

Community responses decode `competitions` with nested `divisions`, `medalCount`, and owner teaching
fields. The old flat `competitionInfoList` remains a read fallback. Writes send only `competitions`,
only for COMPETITION, including an empty list after final deletion. Wire grouping uses exact trimmed
name/year; repeated registered IDs are emitted only on the first group. Unknown medals become
participation, optional enums become absent, and legacy OVER kilograms are retained.

User responses tolerate absent/unknown roles and optional verification/image fields. Image IDs are
Long; blank/default/defaultImage URLs normalize to absence. OWNER is the only owner badge role.
ImageKit uses its anonymous client with a 60-second timeout, `useUniqueFileName=true`, and folders
`community/profile` or `community/verification`. Successful account linking is required after
registration. Owner submission returns a user object, not a Boolean. Registered-image metadata is
not sufficient to declare upload completion. Live-server compatibility remains for user validation.


## FCM registration and notification contracts (2026-11-19)

`PushRegistrationRepository` owns synchronization. `PushTokenClient` is the injected platform boundary;
its Firebase implementation lives in app. `SessionRepository` serializes logout/account changes with
registration through a single coordinator. No data-to-app dependency was added.

- `POST api/user/appInfo`: explicit Bearer snapshot and `fcmToken`, installation UUID `deviceId`,
  `osType=ANDROID`, `osVersion`; HTTP success, `success=true`, and boolean `data=true` are all required.
  The former unused bare-Boolean UserRepository/UserService path was removed to keep one owner.
- `POST api/auth/logout`: explicit old-session Bearer and `accessToken`, `refreshToken`, optional cached
  `fcmToken`; attempted before local clear. Missing credentials skip HTTP. Failure never prevents SDK/local clear.
- Both use a dedicated 8-second client without profiling, redirects, or automatic retries. Registration
  token expiration reuses the existing refresh coordinator once, restricted to the original session revision.
- `GET api/notice/unread-count` returns integer `data` represented as Long, not a nested count object.
  Repository-owned unread state applies results only to the original session revision and clears on account changes.
- Click `type`/`data` are strings. BOARD_DETAIL, BALANCE_DETAIL, COMPETITION_DETAIL map to positive ASCII
  numeric detail paths and pass the common same-origin URL allowlist. No notice-read API is invented.
- Click extras may also carry `pushType` (server FcmPushType string), used only for the `push_open`
  `notice_type` analytics value. It marks the intent as a push tap even without a destination, is
  lowercased and recorded only when it is a known dictionary value, never selects a destination, and is
  removed together with `type`/`data` after reading.
- `push_registration` Preferences DataStore holds encrypted SDK token, `pending_deletion`, and installation
  UUID. It survives session clear and is excluded from backup/device transfer. Permission request history
  uses separate local preferences, also excluded from transfer.

The full lifetime, current Android differences, and pending server agreements are in
[Android FCM](../../../../app/docs/development/fcm.md).

## MY settings

- Settings shares the process-local six-hour bootstrap cache with splash and the app-root update re-check. `BootStrapRepository` also stores the recommended-update version the user answered with "later" in the `app_update` Preferences DataStore (device value, kept across logout and included in backup like `profile_hints`). Public documents use the configured web origin. Support email and Play Store URL accept build overrides.
- Authenticated notice GET/POST require the four original booleans. Only explicitly edited competition and balance-result preferences travel on POST; an omitted key keeps the server value. A missing/null competition response value defaults to false, and a missing/null `balanceResultEnabled` defaults to true. Balance-result push is filtered by `balanceResultEnabled` only, independent of `communityEnabled`. A serialized writer above the settings navigation entries keeps the draft scoped to its session revision.
- Login saves provider and user ID with the encrypted session. Logout and session expiration retain the recent provider hint. Successful withdrawal (including U0004) clears it. A rejected or failed withdrawal keeps the session.
- The device-local analytics preference is independent of sign-in. The app applies it to Firebase on startup and filters both native and bridged events in one analytics repository.

HTTP 오류 코드 U0017은 계정 이용 제한을 뜻한다. 선택 필드 `data.suspendedUntil`을 읽을 수 없으면 종료 시각 없이 전달한다.

### 명시적 로그아웃 상태

SessionRepository.explicitlySignedOut은 프로세스 시작 시 false이며 사용자 로그아웃 또는 탈퇴로 로컬 세션을 정리하면 true가 된다. 새 세션 저장 시 false로 돌아간다. 자동 만료는 이 값을 변경하지 않는다.

## SNS login

`POST api/auth/sns-login` sends `snsProvider` and `accessToken`. The latter carries the Kakao access token or Google ID token. The public client omits the stored Bearer token and never triggers session refresh.

As on iOS, a successful HTTP response requires `success=true` and non-null `data` without requiring a particular success code. Only `isNewUser=true` enters signup. This requires a nonblank `tempToken` held in memory. Other responses require both nonblank session tokens. The repository normalizes placeholder profile images and saves the encrypted session before returning `SignedIn`.

## 백업 복원과 키 유실

`jiu_jitsu_app_prefs`는 백업 및 기기 간 전송에서 제외한다. 키 유실 또는 손상된 암호문을 감지하면 읽은 스냅샷이 여전히 유효할 때만 최근 로그인과 게스트 선택을 포함해 전체 저장소를 비운다. 토큰 쌍은 하나의 스냅샷에서 읽고 한쪽이라도 복호화에 실패하면 둘 다 반환하지 않는다. 푸시 토큰 복구 시 설치 ID와 폐기 대기 상태는 유지한다.
