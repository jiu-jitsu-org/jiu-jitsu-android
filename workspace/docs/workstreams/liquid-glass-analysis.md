# Liquid Glass 배경 오정렬·과도한 굴절 분석

- 분석일: 2026-11-19
- 요청: 겹친 바로 뒤의 View와 다른 내용이 보이는 현상, 배경이 과하게 왜곡되는 현상 재분석.
- 범위: 현재 소스·Android/Chromium 렌더링 계약·좌표 수식 검토 및 수치 계산.
- 구현 수정/기기 이미지 비교는 하지 않았다. 아래의 수치 확대율은 셰이더 좌표식의 계산값이며,
  실제 기기 전체 화면이나 최종 블러 영상이 102배 확대됐다는 뜻이 아니다.

> 후속 조치: 사용자의 원복 요청으로 이 문서에서 분석한 Home WebView Bitmap 추출 경로는
> 삭제되었다. 아래는 삭제 전 코드의 분석 이력이며 현재 구현에 대한 설명이 아니다.
> [원복 범위와 대안](home-webview-glass-alternatives.md)을 참고한다.

## 결론

증상에 대응하는 두 가지 구현 문제가 있다. 웹 배경 추출의 스크롤 보정 누락과, 국소 확대율이
지나치게 커지는 굴절 좌표식이다. 여기에 배경 갱신 지연과 좌표계 혼용 위험이 별도로 존재한다.
굴절 강도만 줄이면 웹 배경의 오정렬은 남으므로 추출 좌표부터 교정해야 한다.

| 우선순위 | 발견 사항 | 직접 관련된 증상 | 판단 근거 |
| --- | --- | --- | --- |
| 1 | WebView 직접 draw 전에 scrollX/Y 보정 누락 | 바로 뒤가 아닌 다른 문서 구간이 보임 | 앱 코드와 AOSP/Chromium의 Canvas 계약 비교 |
| 2 | 10dp 림 구간/5dp 굴절의 국소 좌표 변화율이 거의 0 | 가장자리에서 내용이 심하게 늘어남 | 현재 셰이더의 radial mapping 수치 계산 |
| 3 | 80ms 지연 갱신이며 실제 표시 프레임과 비동기 | 스크롤 중 뒤 배경이 늦게 따라옴 | Handler 예약 및 갱신 트리거 확인 |
| 추가 위험 | window/root/layer 좌표의 원점을 명시적으로 변환하지 않음 | 이동/배치 조건에 따라 배경이 어긋날 수 있음 | 코드에서 다른 좌표 API의 값을 직접 합성 |

## 1. WebView 하단 추출에 현재 스크롤 보정이 없다

위치: `core/webview/.../WebViewPage.kt`의 `updateBackdrop`, 현재 63~72행.

현재 Canvas는 1/2 해상도 변환과 하단 띠 crop만 적용하고 `view.draw(canvas)`를 직접 호출한다.
그 전에 현재 `view.scrollX`, `view.scrollY`를 음수로 적용하는 과정이 없다.

AOSP의 일반 View 렌더링 및 drawing cache 경로는 `draw(canvas)`를 호출하기 전에 스크롤을
음수로 이동한다. Chromium의 소프트웨어 WebView 경로도 전달된 Canvas에 이러한 변환이
있다는 계약으로 동작하며, 내부 JavaCanvasHolder는 scroll correction을 양수로 되돌린다.
직접 draw 경로에서 호출자 측 변환을 생략하면 일반 표시 경로와 다른 문서 좌표가 선택된다.

- [AOSP View.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/java/android/view/View.java):
  `updateDisplayListIfDirty` 및 drawing cache에서 draw 전에 적용하는 scroll translation.
- [Chromium JavaCanvasHolder](https://chromium.googlesource.com/chromium/src/+/00b861abe677c1df2e83895e6ebac39cf5c96f7a/android_webview/browser/gfx/java_browser_view_renderer_helper.cc):
  소프트웨어 Canvas에 scroll correction을 적용하는 경로.

정지 위치가 0일 때는 두 경로의 차이가 없어서 초기 화면만 보면 놓치기 쉽다. 스크롤한 뒤에는
보정 누락분이 누적 문서 스크롤만큼 남는다. 예를 들어 scrollY=1200px이면 source 위치가
1200px 어긋날 수 있다. 1/2 크기로 그렸다가 복원해도 이 좌표 오차는 없어지지 않는다.

수정 방향은 crop과 scroll을 함께 source 좌표로 변환하는 것이다. 기본 형태는
`translate(-scrollX, -scrollY - cropTop)`이며, 실제 비트맵 크기에서 계산한 X/Y 배율을 사용한다.
원본 WebView를 scrollTo/reload하여 맞추는 방식은 기존 화면/입력을 바꾸므로 사용하지 않는다.
기기 픽셀 일치 여부와 WebView 공급자별 동작은 수정 후 별도 확인해야 한다.

## 2. 작은 이동량이라도 굴절의 국소 확대율은 매우 크다

위치: `core/ui/.../DockGlassSurface.kt`의 `DockGlassMaterial` 및 `GlassLens.main`.

현재 굴절 영역은 10dp, 최대 이동은 5dp이며, 림 진행률을 smoothstep한 뒤 다시 제곱한다.
직선 림의 법선 방향에서 현재 좌표식을 정리하면 다음과 같다.

```text
t = 림 안쪽부터 바깥까지의 진행률 (0..1)
s(t) = 3t² - 2t³
u(r) = r - bend × s(t)²
du/dr = 1 - 2 × (bend / lensWidth) × s(t) × 6t(1-t)
```

현재 값 bend=5, lensWidth=10에서 t를 100,001개로 나누어 계산한 결과:

- `t ≈ 0.68377`, 가장자리에서 안쪽으로 약3.16dp인 구간.
- 최소 `du/dr ≈ 0.00979071`.
- 법선 방향의 이론적 국소 확대율 `1 / (du/dr) ≈ 102.14`.

즉, 림의 일부 출력 구간이 극히 좁은 source 구간을 늘여 읽는다. 최대 이동량이 5dp라는 사실만으로
왜곡이 약하다고 판단할 수 없다. 이후 12dp 블러가 적용된 내용을 읽기 때문에 최종 화면은
계산값 그대로의 선명한 확대 영상보다 늘어지는 색 띠/경계처럼 보일 수도 있다.

같은 식에서 bend만 바꿨을 때의 계산값은 다음과 같다. 이는 수정 후보의 수학적 비교다.

| 최대 굴절 | 최소 좌표 변화율 | 최대 이론적 국소 확대율 |
| --- | --- | --- |
| 5dp (현재) | 0.00979 | 102.14 |
| 2dp | 0.60392 | 1.66 |
| 1dp | 0.80196 | 1.25 |
| 0.75dp | 0.85147 | 1.17 |

수정 시 RGB 분산을 우선 0으로 두고, 국소 좌표 변화율의 하한을 보장하는 약한 굴절부터 조절하는
것이 적절하다. 단순히 새로운 이동 상수 하나를 정하는 것보다 확대율을 제한하는 재질 계약이 필요하다.

참고: [AGSL 좌표계](https://developer.android.com/develop/ui/views/graphics/agsl/agsl-vs-glsl).
위 확대율 수치는 공식 문서의 수치가 아니라 현재 프로젝트 수식에 대한 직접 계산이다.

## 3. 실제 표시 프레임과 배경 프레임이 다르다

위치: `WebViewPage.scheduleBackdrop()`의 `postDelayed(..., 80L)`.

배경은 스크롤/레이아웃/로드 등의 이벤트에서 예약되어 최대 약12.5fps로 갱신된다. 본문은 일반
하드웨어 표시 경로로 별도로 움직이므로 움직이는 동안 바로 뒤의 최신 프레임과 일치하지 않는다.
예를 들어 본문이 1000dp/s로 이동하면 80ms 차이는 약80dp 위치 차이로 보일 수 있다.
이 값은 속도/지연에 따른 예시이며 기기에서 측정한 지연값은 아니다.

또한 웹 내부 애니메이션·비동기 이미지 변경을 포함한 모든 onDraw/invalidate에 연결된 구조가
아니므로, 스크롤 없이 내용만 변경되면 오래된 배경이 남을 가능성도 있다.

수정 방향은 원본과 배경 프레임의 timestamp/scroll offset을 함께 다루고, 표시 중인 도크에
필요한 영역만 프레임에 맞춰 갱신하는 것이다. 무조건 WebView 전체를 매 프레임 재렌더링하거나
기존에 native crash가 발생했던 WebView GL functor 재생 경로로 돌아가서는 안 된다.

## 4. 좌표계 정규화가 명시적이지 않다

- 웹 래스터 원점은 `view.getLocationInWindow()`의 window 좌표다.
- 이 값을 `MainActivity`의 Scaffold-local GraphicsLayer에 그대로 배치한다.
- 도크는 `positionInRoot()`의 root 좌표를 반대로 빼서 배경을 읽는다.
- MY의 nativeBackdrop은 MainTabHost 내부 Box의 local 좌표로 기록된다.

일반 전체 화면에서 각 원점이 0으로 일치하면 문제를 감출 수 있다. 부모 이동·인사 전환·다른
root 배치에서는 이 동일성을 전제할 수 없다. 따라서 이 항목은 추가 위험이며 현재 정지 화면
증상의 원인으로 기기에서 확정한 것은 아니다.

공급자 원점과 소비자 좌표를 같은 root로 변환하고, 가능한 경우 두 LayoutCoordinates 사이의
상대 변환으로 계산해야 한다. WindowInsets나 특정 status-bar 높이를 상수로 빼는 보정은 적절하지 않다.

## 권장 수정·검증 순서

1. 굴절/RGB 분산을 끈 상태에서 원본과 1:1 대응하는 source rect부터 확정한다.
2. WebView scroll/crop 변환을 고치고, window/root/layer 좌표를 통일한다.
3. 정지·스크롤·홈 재선택·탭 왕복·3/4칸 폭 전환에서 원점/배율/scroll offset을 수치로 확인한다.
4. 배경 갱신 시점과 표시 프레임의 차이를 줄인다. 성능·메모리와 renderer 안전 경계는 유지한다.
5. 약한 굴절을 다시 적용하고 좌표 변화율의 하한을 검사한다. RGB 분산은 마지막에 조정한다.

추천 구조는 배경 공급자가 image/layer와 함께 source bounds·좌표 변환·scroll offset·timestamp를
제공하고, 유리 컴포넌트는 그 계약으로 전달받은 배경을 처리하는 방식이다. 현재의 단순한
`GraphicsLayer` 인자와 서로 다른 좌표를 암묵적으로 조합하는 방식보다 원인 추적이 쉽다.

이전 빌드/단위 테스트/상호작용 확인은 앱 실행과 전환 안정성을 확인했지만, 해당 source rect의
정확성과 굴절 좌표식의 국소 확대율을 검증하지 못했다. 이번 분석을 시각적 수정 완료로 간주하지 않는다.
