package kr.bjj_oss.webview

import android.animation.ValueAnimator
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.content.Context
import android.content.res.Configuration
import android.view.MotionEvent
import android.webkit.WebView

/**
 * WebView 본문의 실제 스크롤을 보고한다. px → dp 변환은 사용하는 feature가 담당한다.
 * 손을 뗀 관성도 사용자 입력으로 유지하고, 직접 실행한 맨 위로 애니메이션은 따로 구분한다.
 * Compose nestedScroll로 WebView 내부 스크롤을 추측하지 않으므로 DOM reload가 필요 없다.
 */
internal class RootScrollWebView(context: Context) : WebView(context) {
    val pull = WebPullGesture(this)
    var report: ((Float, Float, Boolean) -> Unit)? = null
    private var userMotion = false
    private var programmatic: ValueAnimator? = null
    private val settled = Runnable { userMotion = false; reportPosition() }
    /** 디스플레이 크기 변경처럼 px당 CSS 비율이 바뀔 수 있는 설정 변경 뒤 호출한다. */
    var configurationChanged: (() -> Unit)? = null

    // WebView는 생성 때 textZoom에 fontScale을 넣어 두고 이후 갱신을 보장하지 않는다.
    // Activity가 글꼴 변경을 재생성 없이 받으므로 같은 값을 직접 맞춘다.
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        syncTextZoom(newConfig.fontScale)
        post { configurationChanged?.invoke() }
    }

    // 숨은 탭처럼 창에서 떨어져 있던 동안의 변경은 다시 붙을 때 맞춘다.
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        syncTextZoom(resources.configuration.fontScale)
    }

    private fun syncTextZoom(fontScale: Float) {
        val zoom = textZoomFor(fontScale)
        if (settings.textZoom != zoom) settings.textZoom = zoom
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { programmatic?.cancel(); programmatic = null; userMotion = true; removeCallbacks(settled) }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> postDelayed(settled, 160L)
        }
        if (pull.handle(event) { super.onTouchEvent(it) }) return true
        return super.onTouchEvent(event)
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        if (w != ow || h != oh) pull.cancel()
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        reportPosition()
        // 프레임마다 관성 종료 시점을 연장한다. 프로그램 이동은 userMotion=false다.
        if (userMotion) { removeCallbacks(settled); postDelayed(settled, 160L) }
    }

    fun reportPosition() {
        report?.invoke(scrollY.toFloat(), (computeVerticalScrollRange() - height).coerceAtLeast(0).toFloat(),
            userMotion && programmatic == null)
    }

    fun scrollToDocumentTop() {
        programmatic?.cancel()
        userMotion = false
        val animation = ValueAnimator.ofInt(scrollY, 0).apply {
            duration = 300L // UIKit의 duration은 공개되지 않아 Android 스크롤 명령의 값으로 정의한다.
            addUpdateListener { scrollTo(0, it.animatedValue as Int) }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (programmatic === animation) programmatic = null
                }
            })
        }
        programmatic = animation
        animation.start()
    }

    fun clearScrollReporting() {
        programmatic?.cancel()
        programmatic = null
        userMotion = false
        removeCallbacks(settled)
        report = null
    }
}
