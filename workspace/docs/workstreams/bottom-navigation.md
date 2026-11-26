# Android floating Bottom Navigation

- 기준: 저장소 루트 `ios-bottom-navigation-android-spec.md` (2026-11-19).
- 범위: 홈 / 대회 / MY 도크, 스크롤/재선택/보존/시트 연동. 대회 본문은 요구대로 빈 화면.
- 상태: Home 글래스 배경 추출 원복 반영. Android 구현·Debug APK 빌드·추가 단위 테스트·핵심 기기 상호작용 검증 완료. 기존 검사 실패와 웹 공동 검수 항목은 아래 별도 기록.

## 기존 구현 분석

기존 `MainBotomNavigationBar.kt`는 Material3 NavigationBar 내부에서 NavController를 조작했다.
홈/프로필/설정 순서였고 동일 placeholder 아이콘과 일부 클래스명 라벨을 표시했다.
app Scaffold.bottomBar가 본문 높이를 줄였으며 HomeGraph 전체에서 바를 노출해 설정에서도 보였다.
저장/복원 탐색 옵션만으로는 탭 이동 시 composition에서 제거되는 WebView DOM을 보존하지 못했다.
홈 재선택, 스크롤 숨김, 맨 위로, 웹 시트 신호는 연결되지 않았다.

## 현재 Home 배경 정책

사용자 요청(2026-11-19)으로 글래스 전용 Home WebView 캡처와 스크롤 연동/예외 처리를 원복했다.
홈은 기본 반투명 도크, 네이티브 탭은 기존 글래스로 표시한다. 도크 숨김/맨 위로/탭 상태 보존은
최초 요청의 기능으로 유지한다. 아래 구현·검증 중 웹 래스터 관련 설명은 원복 전 이력이다.
현재 제거 범위와 대안은 [Home WebView 글래스 대안](home-webview-glass-alternatives.md)을 따른다.

## 현재 책임과 확장 지점

| 소유자 | 책임 |
| --- | --- |
| `app/MainActivity.kt` | 인셋/시스템 바, 네이티브 backdrop 선택/홈 기본 재질, overlay 배치, 목적지와 도크 상태 동기화 |
| `app/ui/navigation/TabDockController.kt` | 44/8/400dp 경계, 공통 숨김 의도, 탭별 깊이/기준점, 루트/시트 표시 조건 |
| `app/ui/navigation/MainTabHost.kt` | 홈 우선 생성, 로딩/인사 종료 후 사전 생성, 비활성 입력/접근성 차단, 탭별 본문 유지 |
| `core:ui/.../MainBottomNavigationBar.kt` | 외형/선택 캡슐/500ms 전환/접근성. 목적지·인증에 의존하지 않음 |
| `feature:web` | 실제 진입 헤더 갱신, 활성 루트만 스크롤/시트 보고, IME/예약 영역 연결 |
| `core:webview` | 실제 px 스크롤/프로그램 명령, 문서별 SET_SHEET_OPEN 수명, DOM 끝 여백/CSS 변수 |
| `feature:profile` | 활성 MY 진입 갱신, LazyColumn 측정 스크롤 보고, 편집 표면 신호 |
| `feature:competition` | 공개 `CompetitionRoute`, 내부 `screen/CompetitionScreen`, `navigation/CompetitionDestination` |

설정은 MY 헤더 버튼에서 열며 알림/설정/프로필 편집/웹 상세에서는 도크와 원형 버튼을 숨긴다.
MY는 게스트도 접근 가능하고 재선택 시 아무 명령도 보내지 않는다. 홈 재선택과 두 맨 위로 버튼은
동일한 증가 토큰 명령을 보내며 탭 선택/문서 로드/목록 새로고침을 변경하지 않는다.
화면 전환은 루트 목적지의 Enter/ExitTransition.None을 사용하고, 도크 선택 배경만 이동한다.

대회 실제 개발 시 Route에서 상태/탐색을 연결하고 Screen에서 상태를 렌더링한다. API 계약이
확정되면 repository와 필요한 UiState/ViewModel을 추가한다. 현재는 가짜 목록/로딩/에러/통신이나
미사용 UseCase를 만들지 않는다. MY 대회 기록 편집은 다른 기능이므로 feature 간 의존하지 않는다.
대회 목록이 생기면 TabRootScroll과 맨 위로 토큰을 연결해야 한다(현재 빈 화면에는 명령 대상 없음).

## iOS 대응과 Android 정책

- 기본 도크 272×62dp, 4칸 360×62dp, 기본 항목 88×54dp/아이콘24dp/간격4dp,
  Pretendard SemiBold 12sp, 원형 버튼48dp. iOS PNG 1x/2x/3x를 mdpi/xhdpi/xxhdpi로 복사하고
  트로피 SVG는 동일 path/stroke를 VectorDrawable로 옮겼다.
- 선택 #0091FF, 비선택 #70737C, 선택 캡슐 #D7D8D9, 위쪽 화살표 #292A2E.
- iOS 홈 인디케이터용 `max(B-17,8)`을 Android 버튼 내비게이션 영역에 적용하면 겹친다.
  Android 도크 아래 간격은 `B+8dp`, 예약 R은 `B+8+실측 정책 도크 높이+4dp`다.
  MY contentPadding과 웹 DOM 끝 여백에 R을 사용하고 일반 숨김으로 줄이지 않는다.
- 가용 폭이 360dp보다 좁으면 네 칸 폭을 축소한다. 큰 글자에서는 도크 높이를 늘린다.
  iOS 고정폭/고정 글자 정책보다 Android 접근성/적응형 규약을 우선한다.
- API31+는 네이티브 탭 본문 GraphicsLayer 또는 웹 하단 래스터를 backdrop으로 사용하고
  RenderEffect blur와 tint/border를 적용한다. WebView GL functor를 offscreen layer에서 재생하면
  Android16 에뮬레이터에서 SIGSEGV가 발생해, WebView는 hardware 경로로 한 번만 그린다.
  웹 하단 띠만 1/2 해상도 software Canvas로 최대 약12fps 갱신한다. 파일을 저장하지 않으며
  전체 문서 렌더/전역 software layer는 사용하지 않는다. 정지 화면의 반복 타이머도 없다. iOS 시스템 glass와 광학적 동일성을 주장하지 않는다. API30 이하는 높은 불투명도의
  반투명 배경으로 폴백한다. Android 재질 조정값은 core:ui의 `DockGlassSurface.kt`에서 관리한다.
- iOS의 500ms 도크 전환에 맞추며 본문에는 crossfade를 하지 않는다. 네이티브 맨 위로는300ms다.
- 현재 Android는 루트 NavHost의 저장/복원 경로와 보존된 세 본문을 조합한다. iOS처럼 각 탭의
  별도 NavigationStack을 새로 도입하지 않았다. 현재 상세에서는 도크가 숨겨져 일반 탭 클릭이
  불가능하며, 푸시는 기존 홈 복원 경로를 사용한다. 대회 상세 도입 시 탭별 그래프를 확장한다.
- Activity 재생성/프로세스 종료 후 웹 DOM/폼 복원은 보장하지 않는다. MY Compose 저장 상태는
  기존 rememberSaveable 계약을 따른다. Android Toast의 위치는 플랫폼에 맡기는 기존 정책을 유지한다.

## 검증

스크린샷/이미지 비교는 프로젝트 지침에 따라 실행하지 않았다. 접근성 XML·네이티브 입력·WebView 디버그의 수치로 상호작용을 확인했다.

- `:app:assembleDebug`: 성공. 산출물은 표준 `app/build/outputs/apk/debug/app-debug.apk`에만 둔다.
- `:app:testDebugUnitTest`: 14개 통과(도크 상태 10개 포함).
- `:core:ui:testDebugUnitTest`: 2개 통과. `:feature:profile:testDebugUnitTest`: 1개 통과.
- `:core:webview:testDebugUnitTest`: 12개 중 11개 통과. 새 웹 시트 계약 테스트는 통과.
  기존 `nativeSubviewPathsResolveOnlyAllowedSameOriginScreens`는 `/community/notification`을
  기대하지만 현재 구현은 `/community/notifications`를 허용하여 실패한다. 이 변경은 URL 정책을
  바꾸지 않았으며, 실제 웹 계약에 맞춰 기존 테스트/정책을 정리해야 한다.
- 최종 전체 명령은 `:app:assembleDebug :app:testDebugUnitTest :core:ui:testDebugUnitTest
  :feature:profile:testDebugUnitTest :core:webview:testDebugUnitTest --continue --no-daemon`.
  APK 빌드와 28개 테스트는 성공했으나 위 기존 테스트 1개로 전체 명령 종료 코드는 실패다.
  추가 웹 시트 테스트만 선택한 focused 명령은 성공했다.
- `javap`로 CompetitionDestination.serializer() 생성 확인; 기기 NavHost 등록도 정상 실행.
- `TabDockControllerTest`: 경계/누적/프로그램 이동/overscroll/비활성/상세 복귀/시트/MY/깊이 보존 검증.
- `WebContractTest`: SET_SHEET_OPEN Boolean/잘못된 타입/누락 검증 추가.
- `bash scripts/check-architecture.sh`: 기존 SettingViewModel.kt의
  `UpdateNoticeSettingRequest` DTO import 위반으로 실패. HEAD에도 존재하며 이 작업에서 추가하지 않음.
- Android16 에뮬레이터: 홈→대회 빈 화면→MY, MY→설정과 시스템 Back, 설정에서 도크 숨김,
  MY 아래/위 스크롤의 도크 숨김/복귀 및 MY 재선택 무동작 확인.
- MY 왕복에서 같은 LazyListState와 offset 604px 유지 확인. 검증용 수명 로그는 최종 코드에서 제거했다.
  활성/비활성 때 modifier 노드 구조를 고정해 내부 remember 상태가 초기화되는 문제를 해결했다.
- 실제 홈 문서: 아래 스크롤에서 원형 버튼만 표시, 위 스크롤에서 네 칸 도크 표시,
  네 칸 액션과 원형 액션 모두 문서 스크롤 0으로 이동하고 세 칸 도크 복귀 확인.
  대회 왕복 전후 WebView target ID·문서 메모리 표시·678.33 CSSpx 위치 유지,
  맨 위로 이후에도 같은 문서 표시 유지로 reload 없음 확인.
- 실제 AppBridge로 SET_SHEET_OPEN(true/false)를 전달해 도크 숨김/복귀 확인.
- 320dp 너비·글자 배율2.0의 대회 화면에서 세 라벨이 잘리지 않는 것 확인. 검사 후 화면 크기와
  글자 배율1.0을 복구하고 임시 웹 메모리 표시·디버그 포트 연결을 제거했다.
- 현재 웹 글쓰기 FAB는 새 예약 높이 변수를 사용하지 않아 도크와 겹칠 수 있다. 웹 저장소에서
  `--app-tab-bar-reserved-height`를 FAB 위치에 연결해야 한다. 앱에서 웹 DOM 선택자에 의존하는
  임의 스타일 보정은 추가하지 않았다.
- iOS 실기기와 유리 효과/애니메이션 비교 및 실제 웹 FAB/중첩 CSS 스크롤/웹 시트/IME 검수는 별도 필요.

## 추가 요청: Liquid Glass 배경

> 후속 분석(2026-11-19): 배경 위치와 굴절 수식에 문제가 발견되었다.
> [오정렬·과도한 굴절 분석](liquid-glass-analysis.md)을 우선 참고한다. 아래의 과거 실행/오류 없음
> 검증은 배경 위치 및 광학적 정확성을 보장하지 않는다. 이후 사용자 요청으로 웹 배경 추출 경로를 제거했다.
> 현재 상태는 [Home WebView 글래스 대안](home-webview-glass-alternatives.md)을 참고한다.

사용자가 배경을 Liquid Glass처럼 적용하도록 확인했다. 기존의 높은 흰색 틴트와 단일 테두리만으로
유리가 충분히 드러나지 않아, 표시 전용 재질을 `core:ui/.../components/DockGlassSurface.kt`로 분리했다.

- API33(Android13)+: 실제 backdrop을 12dp 블러 처리한 뒤 AGSL 캡슐 렌즈를 적용한다. 캡슐
  중심선에서 가장 가까운 점으로 법선을 계산하고, 가장자리10dp 구간에서만 최대5dp 굴절과
  0.45dp RGB 분산을 적용한다. 가운데 콘텐츠는 과도하게 왜곡하지 않는다.
- 렌즈에는 어두운 배경 밝기 보정과 방향성 반사가 있다. 그 위에 흰색24% 틴트, 세로 광택,
  방향에 따른 0.75dp 외곽 림과 0.5dp 안쪽 반사선, 10dp 외부 그림자를 합성한다.
- API31/32는 실제 배경 블러와52% 틴트/반사선, API26~30은90% 틴트/반사선으로 표시한다.
  구버전에서는 AGSL 굴절을 호출하지 않는다.
- 도크와 원형 버튼은 같은 재질 설정을 공유한다. 아이콘/글자/선택 캡슐은 배경 효과 밖에서 그려
  선명도와 기존 선택 색상을 유지한다. 크기·탭 전환·스크롤 정책은 변경하지 않는다.
- WebView 하드웨어 렌더 경로와 작은 하단 래스터를 사용하는 기존 안전 경계도 유지한다.
  효과를 위해 페이지를 reload하거나 WebView 전체를 software layer로 바꾸지 않는다.
- iOS 시스템 Liquid Glass의 실제 내부 광학 모델과 동일한 구현이라고 주장하지 않는다.
  Android의 AGSL/RenderEffect를 이용한 유사 재질이며, 강도는 DockGlassMaterial에서 조절한다.

기반 API: [RuntimeShader](https://developer.android.com/reference/android/graphics/RuntimeShader),
[RenderEffect](https://developer.android.com/reference/android/graphics/RenderEffect).

추가 검증 결과:

- `:app:assembleDebug :core:ui:testDebugUnitTest :app:testDebugUnitTest --no-daemon`: 성공.
  core:ui 2개/app 14개, 총16개 테스트 통과. 배경 장식만 변경해 구현을 반복하는 새 테스트는 추가하지 않았다.
- Android16 에뮬레이터: 실제 AGSL 초기화, 홈→대회→MY→홈 왕복, 홈 스크롤 원형 버튼 표시,
  원형 맨 위로 이후 세 칸 도크 복귀를 확인했다. 동일 앱 프로세스의 AndroidRuntime/HWUI/
  OpenGLRenderer 오류 기록은 없었다. 검증 APK를 에뮬레이터에 설치했다.
- 스크린샷/이미지 비교는 수행하지 않았다. iOS 실기기와 광학적으로 동일하다고 검증한 것은 아니다.
  API26~32 폴백은 해당 OS 기기에서 별도 확인하지 않았다.
