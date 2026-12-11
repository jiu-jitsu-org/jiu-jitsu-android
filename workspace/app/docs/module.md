# app

앱 시작, 루트 NavHost, 탭 수명, 시스템 바와 푸시 진입을 조율한다. 화면 간 이동은 앱에서 연결하고 기능별 화면 상태는 담당 기능에 둔다.

웹에서 벨트 로그인 화면을 열면 앱 루트가 최초 로그인과 같은 edge-to-edge 및 밝은 상태바 아이콘을 적용한다. 웹 서브뷰로 돌아가면 해당 화면의 상태바 배경을 복원한다.

## 설정 문서 경로

`workspace/local.properties`에 웹 origin 기준 상대 경로를 지정한다. 공지사항은 `NOTICES_PATH`, 서비스 이용약관은 `SERVICE_TERMS_PATH`, 개인정보 처리방침은 `PRIVACY_POLICY`, 마케팅 정보 수신 동의는 `MARKETING_POLICY`, 커뮤니티 운영정책은 `COMMUNITY_GUIDELINES_PATH`를 사용한다. 디버그 빌드는 각 키에 대응하는 `DEV_` 값이 있으면 우선 사용한다.

## 앱 링크 진입

공유 링크(`https://<웹>/community/{id}` · `/community/balance/{id}` · `/competition/{id}`)와 웹 '앱으로 보기'의 앱 주소(`bjjossapp://open?url=<퍼센트 인코딩된 https 주소>`)는 [LinkEntryActivity](../src/main/java/kr/bjj_oss/LinkEntryActivity.kt)가 받아 주소만 `MainActivity`로 넘긴다. 카카오톡처럼 새 작업 없이 여는 앱 작업 안에 앱이 하나 더 생기지 않게 하고, 외부 Intent의 extras는 넘기지 않는다.

- 받는 호스트는 빌드가 보는 웹 주소(`WEB_ORIGIN` · `DEV_WEB_ORIGIN`)의 호스트 하나다. `app/build.gradle.kts`가 매니페스트 `WEB_HOST`로 넣고, 웹 주소가 없으면 예약 호스트 `invalid.invalid`라 아무 링크도 받지 않는다.
- intent-filter는 숫자로 시작하는 경로(`/community/1…` ~ `9…`, `/community/balance/…`, `/competition/1…` ~ `9…`)만 받아 글쓰기 · 검색 · 목록 링크는 브라우저에 남긴다. `pathAdvancedPattern`(정규식)은 API 31부터라 minSdk 26에서는 쓰지 않는다. 그래서 `/community/12/edit` 같은 링크는 앱이 받지만 열지 않는다(앱만 열림). 최종 검사는 [AppLinkParser](../src/main/java/kr/bjj_oss/push/AppLinkParser.kt) 한 곳이다: https만, 웹 origin과 같은 호스트 · 포트, 세 상세 경로(`[1-9][0-9]*`)만. 앱 주소는 `url` 값을 한 번만 디코딩해 같은 검사를 하므로 중첩 앱 주소는 버린다. 쿼리(`commentId` · `utm_*`)는 그대로 상세에 넘긴다.
- 통과한 링크는 푸시와 같은 보류 값에 들어가 같은 흐름으로 열린다([FCM 지침](development/fcm.md)). 진입 기록(`app_open` · `deeplink_open`의 `from`)은 iOS와 같이 안쪽 https 주소의 `utm_medium=share`면 `share_link`, 아니면 앱 주소로 왔으면 `scheme`, https 링크면 `deeplink`다.
- https만 받으므로 debug의 로컬 http 웹(`http://10.0.2.2` 등)으로는 링크를 확인할 수 없다. 포트가 있는 웹 주소는 파서가 포트까지 맞추지만 App Links 자동 검증(443 기준) 대상은 아니다.
- App Links 자동 검증은 웹의 `/.well-known/assetlinks.json`에 설치한 빌드의 서명 지문이 있어야 된다. 검증이 안 된 기기에서는 https 링크가 브라우저로 열리고 앱 주소만 동작한다. 확인: `adb shell pm get-app-links kr.bjj_oss`.

## ViewModel 구현

- [PushNavigationViewModel](../src/main/java/kr/bjj_oss/push/PushNavigationViewModel.kt)
- [SplashViewModel](../src/main/java/kr/bjj_oss/ui/SplashViewModel.kt)
- [AppUpdateViewModel](../src/main/java/kr/bjj_oss/ui/update/AppUpdateViewModel.kt)

## 관련 문서

- [Project Documentation](index.md)

앱 진입과 홈 진입에서는 알림 권한을 묻지 않는다. 글·댓글 등록 성공과 밸런스 투표 후 알림 권한 안내는 앱 루트가 관리한다. 지연 시간과 재노출 정책은 [FCM 지침](development/fcm.md)을 따른다.

## 로그인 세션 복원

시작 로그인에서 직접 둘러보기를 선택하면 다음 실행부터 인증 인사 없이 게스트 홈을 연다. 푸시 진입과 웹 로그인 닫기는 선택을 변경하지 않는다. 로그인 성공 시 선택을 지우며 세션 만료 시에는 기억한 선택을 적용하지 않는다.

앱 재시작 시 저장된 세션을 갱신하면 곧바로 홈으로 이동한다. 루트의 [StartupProfileViewModel](../src/main/java/kr/bjj_oss/ui/StartupProfileViewModel.kt)이 새 토큰으로 프로필을 조회하며, 계정이 바뀌면 늦게 도착한 결과를 캐시에 쓰지 않는다. 세션 만료가 확정되면(갱신 응답 `A0002` · `A0003` · `A0009` · `U0002`, 영구 정지 `U0018` 포함 — 차단 안내 화면은 아직 없음) 로그인 경로로 이동한다.

### 시작 확인 순서 (iOS `SplashFeature`와 같음, #20)

[SplashViewModel](../src/main/java/kr/bjj_oss/ui/SplashViewModel.kt)은 버전 확인과 저장된 세션 갱신을 동시에 시작하고, 둘 다 끝나면 [decideStartup](../src/main/java/kr/bjj_oss/ui/StartupDecision.kt)으로 한 번만 판단한다: 꼭 필요한 업데이트 → 연결 실패 → 권장 업데이트 → 진행.

- 버전 확인은 최대 3초. 실패 · 초과(운영 서버에 ANDROID 값이 없어 400 `V0001`인 경우 포함)는 최신으로 보고 안내 없이 진행한다.
- 세션 갱신은 최대 10초 기다린다. 갱신 토큰은 서버에서 1회용으로 바뀌므로 요청은 앱 수명 scope(`@ApplicationScope`)에서 끝까지 돌리고 기다림만 끊는다. 다시 시도는 아직 도는 요청에 합류한다.
- 세션 만료가 아닌 실패(망 없음 · 5xx · 408 · 시간 초과)는 토큰을 지우지 않고 '서버에 연결하지 못했어요' 안내와 [다시 시도]를 띄운다. 다시 시도는 버전 확인과 갱신을 둘 다 다시 한다.
- 안내가 떠 있는 동안 [NetworkMonitor](../src/main/java/kr/bjj_oss/system/NetworkMonitor.kt)(`registerDefaultNetworkCallback`, `ACCESS_NETWORK_STATE`)로 망을 보고, 끊김을 본 뒤 다시 연결되면 1초 뒤 한 번 다시 시도한다. 연결된 채 실패했으면 끊김 → 연결을 볼 때까지 기다린다. 안내가 닫히면 콜백을 해제한다.
- 시작 안내는 바깥 터치로 닫히지 않는다. 연결 실패 · 권장 안내에서 뒤로 가기는 안내를 남긴 채 `moveTaskToBack(true)`로 백그라운드로 보낸다(Android 12 이상 첫 화면 뒤로 가기와 같게).

## 앱 업데이트 안내 (#19)

서버 `GET /api/bootstrap/info`의 `minVersion` · `nowVersion`을 `BuildConfig.VERSION_NAME`과 마디별 숫자로 비교한다(`:core:model` `AppVersionPolicy`, 설정의 업데이트 표시도 같은 규칙). `needForceUpdate`는 쓰지 않는다.

- 꼭 필요(설치 < min): 앱 루트의 [AppUpdateViewModel](../src/main/java/kr/bjj_oss/ui/update/AppUpdateViewModel.kt)이 스플래시 · 쓰던 화면 위에 닫을 수 없는 안내를 띄운다. 뒤로 가기는 앱을 닫고, [업데이트]는 스토어(`SETTINGS_STORE_URL`)를 열고 안내를 남긴다. 안내 중엔 푸시 이동을 하지 않는다. 스플래시는 백 스택에서 빠지므로, 앱이 다시 보일 때(ON_START) 스플래시가 아니면 저장소의 6시간 캐시로 다시 확인한다. 프로세스 복원으로 홈이 바로 열리면 목적지가 정해질 때 새로 받는다. 스플래시에서 홈으로 넘어갈 때는 확인하지 않는다(iOS와 같음).
- 권장(min ≤ 설치 < now): 스플래시가 한 번 안내한다. [나중에]는 그 버전을 저장해 같은 버전으로는 다시 묻지 않고, [업데이트]는 스토어를 열고 진행한다. 푸시로 연 실행은 건너뛴다.
- 분석 `app_update_prompt`: `update_type`(force · optional) · `action`(view · update · later) · `from`(launch · resume), iOS와 같은 시점.

## 시작 화면

MainActivity의 시작 창은 BeltSplash와 같은 파란색을 사용한다. Android 12 이상에서는 투명 벡터로 시스템의 기본 아이콘을 대체한다. 로고와 패턴은 Compose가 그리며, 연결 실패와 업데이트 안내를 표시할 수 있도록 시스템 시작 창을 연장하지 않는다. BrandBlue 변경 시 앱의 splash_background도 함께 갱신한다.

## 화면 방향

폰은 세로로 고정하고(iOS와 같음) 태블릿 · 폴더블 안쪽 화면은 회전을 허용한다. MainActivity가 `onCreate`와 `onConfigurationChanged`에서 기기의 최대 창 짧은 변이 600dp 미만이면 `SCREEN_ORIENTATION_PORTRAIT`, 아니면 `SCREEN_ORIENTATION_UNSPECIFIED`를 요청한다. 판정은 [PhoneOrientation](../src/main/java/kr/bjj_oss/PhoneOrientation.kt)에 있다.

- 600dp는 Android 16(targetSdk 36)이 방향 요청을 무시하는 큰 화면 기준과 같다.
- 현재 창이 아니라 최대 창으로 판정해 큰 화면에서 멀티 윈도우로 창을 좁혀도 세로로 잠기지 않는다.
- 매니페스트 `configChanges`로 회전 · 접기 · 펼치기는 Activity를 다시 만들지 않고 `onConfigurationChanged`에서 다시 판정하므로 폴더블을 접으면 세로 고정, 펼치면 회전 허용으로 바로 바뀐다. `density`도 받으므로 바깥 · 안쪽 화면의 density가 다른 기기도 재생성 없이 이곳에서 판정한다.
- 매니페스트 `screenOrientation`은 Android 15 이하 큰 화면에서 레터박스를 만들므로 쓰지 않는다. 그래서 폰을 가로로 든 채 실행하면 시스템 시작 창이 잠깐 가로로 보일 수 있다.

## 설정 변경과 재생성

MainActivity는 `configChanges`로 다크 모드(`uiMode`) · 글꼴 크기(`fontScale`) · 굵은 글꼴(`fontWeightAdjustment`) · 디스플레이 크기(`density`) · 언어(`locale` · `layoutDirection`) · 키보드 연결(`keyboard` · `keyboardHidden` · `navigation`) 변경도 직접 받는다(#41). 키보드 항목은 하드웨어 키보드를 연결 · 분리할 때의 재생성을 막는다. 재생성되면 홈 · 대회 WebView가 파기돼 보던 상세 · 스크롤 · 글쓰기 입력이 사라지기 때문이다(iOS는 화면을 유지).

- Compose는 `LocalConfiguration` · `LocalDensity` 변화로 다시 그린다. density · fontScale 같은 값을 `remember` 키나 View 필드에 굳혀 두면 재생성 없이 바뀔 때 어긋나므로 매번 읽거나 키에 넣는다.
- 웹 본문 글꼴 크기는 `RootScrollWebView`가 textZoom으로 맞춘다([webview 개발 문서](../../core/webview/docs/development/webview.md) "설정 변경").
- 그 밖의 재생성과 프로세스 종료 뒤 복원은 여전히 DOM을 보장하지 않는다. Android 12+ 배경화면 색(다이내믹 컬러) 변경이 재생성을 일으키는지는 확인 필요.

## 홈 화면 앱 아이콘

Android Studio에서 일반 Run/Debug 시 공유 설정 [app - MainActivity](../../.run/app-MainActivity.run.xml)를 선택한다. 띠 아이콘으로 전환하면 기본 런처 별칭이 비활성화되므로 이 설정은 MainActivity를 직접 실행한다. 런처 진입 경로는 기기 홈 화면에서 현재 아이콘을 눌러 별도로 확인한다.

런처 별칭은 별도 태스크의 LauncherEntryActivity로 연결한다. 이 진입점은 MainActivity를 앱 태스크에서 열고 즉시 종료한다. 푸시는 기존처럼 MainActivity로 직접 전달한다.

[LauncherIcon](../src/main/java/kr/bjj_oss/LauncherIcon.kt)은 프로세스가 백그라운드로 이동하고 3초 뒤 MY 프로필을 확인한다. 그 전에 복귀하면 예약을 취소한다. 프로필 미조회 및 세션 만료 시 기존 아이콘을 유지하고, 띠 미설정·로그아웃·탈퇴 시 기본 아이콘을 사용한다. 전환 실패 시 다음 백그라운드 진입에서 다시 확인한다. 별칭 이름은 AndroidManifest.xml과 LauncherIcon에서 일치해야 한다.

앱 교체 시 [LauncherIconUpdateReceiver](../src/main/java/kr/bjj_oss/LauncherIconUpdateReceiver.kt)가 MY_PACKAGE_REPLACED를 수신해 같은 LauncherIcon 인스턴스로 상태를 검사한다. 활성 별칭이 하나면 변경하지 않는다. 기본과 띠 하나가 함께 활성화되면 띠만 남기고, 모두 꺼졌거나 여러 띠가 활성화되면 기본으로 복구한다. 이후 기존 프로필 기반 전환 정책을 따른다. 업데이트 호환성을 위해 기존 별칭 이름과 초기 활성 상태를 유지한다.

검증 시 앱을 한 번 실행한 기기에서 정상·전체 비활성·중복 상태별로 APK를 덮어 설치하고, 앱을 다시 열기 전에 MAIN/LAUNCHER 조회 결과가 예상한 별칭 하나인지 확인한다. 강제 종료 등으로 시스템 방송이 전달되지 않으면 복구가 실행되지 않을 수 있다.

## 백업 복원과 키 유실

Google 백업과 기기 간 전송에서 세션 DataStore를 제외한다. 재설치 후에는 최근 로그인 표시 없이 로그인 화면에서 시작한다.
