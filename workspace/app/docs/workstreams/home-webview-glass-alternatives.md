# Home WebView 글래스 원복 및 대안 조사

- 날짜: 2026-11-19.
- 요청: 글래스 UI를 위해 추가한 Home WebView의 스크롤 연동/예외 처리를 원복하고 다른 해결 방법 조사.
- 현재 상태: 원복 반영. 대안은 조사 단계이며 구현/화질/성능 검증을 완료한 것이 아니다.

## 원복한 범위

- `WebViewPage`의 software Canvas 하단 Bitmap 추출, 1/2 축소, window 위치 기록을 제거했다.
- 글래스용 80ms Handler 예약과 scroll/layout/load/READY/DOM inset 적용 후 갱신 연결을 제거했다.
- `observeBottomBackdrop`, `WebBackdropFrame`, `onDockBackdrop` API와 구독/해제 코드를 제거했다.
- app의 WebView Bitmap→GraphicsLayer 합성 및 Home 전용 백드롭 레이어를 제거했다.
- Home은 실제 backdrop 대신 `null`을 전달하며, 공통 재질은 블러/굴절 없이 기본 반투명 면을 그린다.
  이 상태는 유리 재현 성공을 뜻하지 않으며, 잘못된 배경을 합성하지 않는 안정화 정책이다.

유지한 기능은 최초 Bottom Navigation 요청의 도크 숨김/복귀, 맨 위로/홈 재선택, 탭별 상태 보존,
웹 시트에 따른 도크 숨김, 하단 콘텐츠 예약이다. `RootScrollWebView`는 이 기능을 위한 위치/입력
보고와 명령만 담당하며 글래스 배경 갱신을 호출하지 않는다. 다른 네이티브 화면의 글래스는 유지했다.

## 대안 비교

| 방법 | WebView 수정 | 실제 뒤 콘텐츠 처리 | 주요 제약 | 판단 |
| --- | --- | --- | --- | --- |
| 기본 반투명 도크 | 없음 | 색상/투명도만 합성, 실제 블러 없음 | 유리 굴절 재현 불가 | 현재 적용한 안정화 정책 |
| 별도 앱 Window + 시스템 background blur | 없음 | OS가 하위 Window를 블러 | Android12+, 기기/시스템 지원과 Window 수명/입력 처리 | Android만 수정할 때 우선 prototype 후보 |
| 기존 Home DOM의 CSS 배경판 + 네이티브 버튼 | 웹 프런트엔드 변경 | 브라우저가 같은 DOM의 배경을 필터링 | 배치·애니메이션·인셋 계약, WebView 버전/성능 | 웹 협업 가능 시 우선 후보 |
| PixelCopy | 경우에 따라 없음 | Window/Surface의 최신 큐 버퍼 복사 | 도크 자기 포함, 지연, Bitmap/GPU 비용 | 단순 교체 비권장, 별도 검증 필요 |
| Haze 등 Compose 효과 라이브러리 | 별도 source 경계 필요 가능 | 캡처 가능한 source에 효과 적용 | 실제 WebView 캡처 호환성 미검증 | 라이브러리 도입만으로 해결된다고 볼 근거 없음 |

## 1. 별도 Window에서 시스템 블러 사용

Android12부터 `Window.setBackgroundBlurRadius()`로 Window 뒤 콘텐츠의 frosted-glass 배경을
만들 수 있다. 이는 같은 Window의 내용을 흐리는 RenderEffect와 다른 기능이다.
도크를 별도 앱 소유의 작은 translucent Window에 표시하는 구조가 전제다.
현재 Activity Window 자체에 호출하면 기존 Compose 도크의 바로 뒤 View를 고르는 해결책이 아니다.
[AOSP Window blurs](https://source.android.com/docs/core/display/window-blurs)

이 프로젝트에는 app 소유 DockWindowHost에서 도크 크기/위치/표시 상태를 연결하는 구조가 후보가
될 수 있다. WebView를 다시 그리지 않고 시스템이 하위 앱 Window를 처리하므로 문서 scroll/crop
변환을 따로 만들 필요가 없다. 이것은 문서 근거에 따른 설계 제안이며 실제 구현으로 입증한 상태는 아니다.

검토할 항목은 바깥 터치 전달, Back/IME, 접근성, 도크 숨김/3·4칸 크기 전환, 원형 버튼,
로그인·상세·Modal과의 Window 순서, 회전/Activity 해제 시 수명이다. app이 Window를 소유하고
feature나 core:webview가 WindowManager를 조작하지 않는 경계를 유지한다.

기기 GPU나 절전 상태 등에 따라 블러가 꺼질 수 있어 `isCrossWindowBlurEnabled`와 상태 listener에
따른 반투명/불투명 폴백이 필요하다. 시스템 블러가 iOS Liquid Glass의 굴절까지 제공하는 것은 아니다.
현재 Android16 에뮬레이터에서 읽기 전용 `adb shell wm disable-blur`의 지원/활성 값은 모두 true였다.
이 값만으로 도크 구현이나 기기별 동작을 검증했다고 판단하지 않는다.
[지원 조건과 폴백](https://source.android.com/docs/core/display/window-blurs#guidelines-to-use-window-blur-in-apps)

## 2. 기존 Home WebView 문서 안에 CSS 유리 배경판 표시

`backdrop-filter`는 브라우저 안에서 해당 요소 뒤의 콘텐츠에 blur/saturate 등의 효과를 적용한다.
Home의 실제 DOM 안에 `pointer-events:none`인 고정 캡슐 배경판을 두고, 버튼/선택/탐색은 기존
네이티브 도크가 담당하는 방식이 후보가 될 수 있다. 전체 탭 UI를 웹으로 이전할 필요는 없다.
이 방식은 공개 기능을 조합한 설계 제안이다.
[Google web.dev 가이드](https://web.dev/articles/backdrop-filter)

배경판은 기존 Home 문서와 같은 렌더링 경계에 있어야 한다. 별도의 투명 WebView를 위에 놓고
CSS 필터를 적용한다고 아래 네이티브/WebView Window 픽셀을 읽는 구조가 되는 것은 아니다.
상위 요소의 filter/opacity 등으로 생기는 Backdrop Root도 확인해야 한다.
[Filter Effects Level 2](https://drafts.csswg.org/filter-effects-2/#BackdropFilterProperty)

필요한 계약은 도크/원형의 bounds, bottom inset, 3·4칸 너비, 큰 글자 높이, 가시 상태와 전환이다.
app이 공통 DockVisualState를 제공하고 프런트엔드는 해당 위치의 배경판만 그리는 방향을 권장한다.
현재 rollback에서는 새 메시지/DOM 선택자/CSS 주입을 추가하지 않았다. 프런트엔드에서 명시적으로
수용할 API를 정한 뒤 개발해야 한다. CSS blur 자체가 Liquid Glass의 물리적 굴절과 같지는 않다.

현재 설치된 실제 WebView에서 읽기 전용으로 확인한 값:

```text
CSS.supports('backdrop-filter', 'blur(12px)') = true
CSS.supports('backdrop-filter', 'blur(12px) saturate(1.2)') = true
```

이는 문법/기능 지원 확인이며, 배경판을 구현해 위치·화질·스크롤 성능을 검증한 결과가 아니다.
진단용 로컬 포트 연결은 확인 후 제거했다.

## 3. PixelCopy를 단순 대체로 쓰기 어려운 이유

PixelCopy는 Window/Surface의 가장 최근 큐 버퍼를 비동기로 복사할 수 있다. Window 버퍼의
합성 결과에 같은 Window의 도크가 있으면 도크도 다시 입력에 포함될 수 있다. 이것은 API가
전체 Window를 대상으로 한다는 사실에서 도출한 현재 구성의 위험이다.
WebView Rect로 crop해도 그 Rect 위에 그려진 동일 Window의 도크만 자동으로 빠지는 것은 아니다.
[PixelCopy 공식 API](https://developer.android.com/reference/android/view/PixelCopy)

단순히 View.draw를 PixelCopy로 교체하면 자기 자신을 다시 블러하는 피드백, 한 프레임 이상의
비동기 차이, Bitmap 갱신 비용을 따로 해결해야 한다. `Builder.ofWindow(View)`도 독립 View 버퍼를
얻는 API가 아니라 그 View가 속한 Window를 고르는 API다.
[PixelCopy.Request.Builder](https://developer.android.com/reference/android/view/PixelCopy.Request.Builder)

하위 Activity Window와 도크 Window를 분리해 source에서 도크를 제외하는 prototype은 가능하지만,
이 경우 먼저 시스템 Window 블러로 요구 외형이 충족되는지 확인하는 편이 구조와 비용 면에서 유리하다.
직접 굴절 shader의 입력 이미지가 꼭 필요할 때 비로소 추가 검토할 후보로 둔다.

## 4. Compose 라이브러리 교체에 대한 판단

Haze는 source 기반 blur/glass를 제공하지만 플랫폼 view의 픽셀이 source Compose graphics layer에
실제로 포함되어야 한다는 제약을 문서화한다. 이 프로젝트의 WebView를 그대로 넣었을 때 native
renderer 문제까지 해결된다는 근거는 이번 조사에서 확인하지 못했다. 해당 View 구성과 WebView
공급자로 prototype을 검증하기 전에는 해결책으로 채택하지 않는다.
[Haze 공식 저장소의 플랫폼 view 설명](https://github.com/chrisbanes/haze#camera-and-platform-views)

## 권장 다음 단계

1. 현재 원복 상태를 유지해 WebView의 정상 동작을 기준으로 삼는다.
2. Android만 수정한다면 시스템 Window 블러를 작은 별도 prototype에서 검증한다.
3. 웹 협업이 가능하고 실제 콘텐츠 뒤의 같은 프레임 효과가 우선이면 Home DOM 배경판을 검증한다.
4. 위치/입력/수명/성능 검증 후 한 방식을 선택하고, 공통 DockVisualState와 렌더러를 분리한다.

기존 software Bitmap 추출에 scroll 보정과 타이머를 다시 덧붙이는 방식은 이번 요청의 대안으로
채택하지 않았다. 검증되지 않은 새 대안도 운영 코드에 넣지 않았다.

## 원복 검증

- `:app:assembleDebug :app:testDebugUnitTest :core:ui:testDebugUnitTest
  :core:webview:testDebugUnitTest --tests kr.bjj_oss.webview.WebContractTest.sheetOpenAcceptsOnlyJsonBooleanAndDefaultsClosed
  --no-daemon`: 성공. app14/core:ui2/웹 시트1, 총17개 테스트 통과.
- 구조 검사: 기존 SettingViewModel.kt의 UpdateNoticeSettingRequest DTO import 위반으로 실패.
  이번 원복에서 추가한 위반이 아니며 범위를 넓혀 고치지 않았다.
- 소스 검사: core:webview/feature:web/app에서 `WebBackdropFrame`, `onDockBackdrop`,
  `observeBottomBackdrop`, `scheduleBackdrop`, WebView의 `view.draw(Canvas)` 합성 참조가 제거됨.
- Android16 에뮬레이터에 APK 설치. 홈 도크 표시, 스크롤 시 원형 맨 위로 표시, 맨 위로 실행 확인.
  홈→MY→홈 왕복 및 맨 위로 이후 세 칸 도크 복귀 확인. 해당 프로세스의 AndroidRuntime/HWUI/
  OpenGLRenderer 오류 기록은 없었다. 스크린샷/이미지 비교는 수행하지 않았다.
