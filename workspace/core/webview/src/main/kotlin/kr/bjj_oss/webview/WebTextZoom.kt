package kr.bjj_oss.webview

/**
 * 시스템 글꼴 크기에 맞는 WebView textZoom(%). Chromium AwSettings가 생성 때 넣는 기본값
 * `(int) (fontScale * 100)`과 같게 계산해 새로 켠 앱과 같은 크기가 되게 한다.
 */
internal fun textZoomFor(fontScale: Float): Int =
    if (fontScale <= 0f) 100 else (fontScale * 100).toInt()
