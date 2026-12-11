package kr.bjj_oss.webview

import org.junit.Assert.assertEquals
import org.junit.Test

/** 재생성 없이 시스템 글꼴 크기가 바뀌어도 웹 본문이 새로 켠 앱과 같은 크기가 되는지 검증한다. */
class WebTextZoomTest {
    @Test fun zoomMatchesWebViewDefaultForScale() {
        assertEquals(100, textZoomFor(1.0f))
        assertEquals(130, textZoomFor(1.3f))
        assertEquals(85, textZoomFor(0.85f))
        assertEquals(200, textZoomFor(2.0f))
    }
    @Test fun invalidScaleFallsBackToDefault() {
        assertEquals(100, textZoomFor(0f))
    }
}
