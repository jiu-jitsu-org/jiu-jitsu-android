package kr.bjj_oss.webview

import android.view.MotionEvent
import android.view.ViewConfiguration
import android.webkit.WebView
import kotlin.math.abs

/** Distances and the touch origin are in physical view pixels. Only one pointer owns a pull. */
interface WebPullListener {
    fun canPull(): Boolean
    fun onPull(distance: Float, startX: Float)
    fun onRelease(cancelled: Boolean)
}

internal class WebPullGesture(private val view: WebView) {
    // 디스플레이 크기가 재생성 없이 바뀔 수 있어 매번 읽는다.
    private val slop get() = ViewConfiguration.get(view.context).scaledTouchSlop
    var listener: WebPullListener? = null
        set(value) {
            if (field !== value) cancel()
            field = value
        }
    private var serial = 0L
    private var tracking = false
    private var ownsStream = false
    private var checking = false
    private var firstProbe = false
    private var lastY = 0f
    private var atTop = false
    private var downX = 0f
    private var downY = 0f
    private var localX = 0f
    private var anchorY = 0f
    private var vertical = false

    fun cancel() {
        if (tracking && ownsStream) listener?.onRelease(true)
        tracking = false
        serial++
        checking = false
        atTop = false
    }

    fun handle(event: MotionEvent, cancelWebTouch: (MotionEvent) -> Unit): Boolean {
        val action = event.actionMasked
        if (action == MotionEvent.ACTION_DOWN) {
            cancel()
            ownsStream = false
            if (listener?.canPull() != true || view.width <= 0) return false
            tracking = true
            vertical = false
            downX = event.rawX
            localX = event.x
            downY = event.rawY
            anchorY = downY
            lastY = downY
            probe(event, first = true)
            return false
        }
        if (!tracking) return ownsStream
        if (action == MotionEvent.ACTION_CANCEL || event.pointerCount != 1 || listener?.canPull() != true) {
            cancel()
            return ownsStream
        }
        if (action == MotionEvent.ACTION_MOVE) {
            val dy = event.rawY - downY
            val dx = event.rawX - downX
            if (!vertical && maxOf(abs(dx), abs(dy)) > slop) {
                if (abs(dx) >= abs(dy)) {
                    cancel()
                    return false
                }
                vertical = true
            }
            if (!ownsStream) {
                val movedUp = event.rawY < lastY
                lastY = event.rawY
                if (movedUp || !atTop || view.canScrollVertically(-1)) {
                    // Leave consumed motion with Chromium. Probe the original touched scroller again.
                    if (!firstProbe || movedUp || view.canScrollVertically(-1)) anchorY = event.rawY
                    if (movedUp) atTop = false
                    if (!checking) probe(event, first = false)
                    return false
                }
                anchorY = minOf(anchorY, event.rawY)
                if (!vertical || event.rawY - anchorY <= slop) return false
                val cancel = MotionEvent.obtain(event)
                cancel.action = MotionEvent.ACTION_CANCEL
                cancelWebTouch(cancel)
                cancel.recycle()
                ownsStream = true
                view.parent?.requestDisallowInterceptTouchEvent(true)
            }
            listener?.onPull((event.rawY - anchorY - slop).coerceAtLeast(0f), localX)
        } else if (action == MotionEvent.ACTION_UP) {
            if (ownsStream) {
                listener?.onPull((event.rawY - anchorY - slop).coerceAtLeast(0f), localX)
                listener?.onRelease(false)
            }
            tracking = false
            serial++
        }
        return ownsStream
    }

    private fun probe(event: MotionEvent, first: Boolean) {
        val token = serial
        checking = true
        firstProbe = first
        val hit = if (first) """
            const scale = (window.visualViewport?.width || innerWidth) / ${view.width};
            window.__ossPullTarget = document.elementFromPoint(${event.x} * scale, ${event.y} * scale);
        """ else ""
        view.evaluateJavascript("""(() => {
            $hit
            let node = window.__ossPullTarget;
            if (!node?.isConnected || node.closest('iframe,input,textarea,select,[contenteditable=true]')) return false;
            while (node) {
                if (node.scrollTop > 0.5 && (node === document.scrollingElement ||
                    /auto|scroll|overlay/.test(getComputedStyle(node).overflowY))) return false;
                node = node.parentElement || node.getRootNode().host;
            }
            return window.scrollY <= 0.5;
        })()""", { result ->
            if (tracking && token == serial) {
                checking = false
                firstProbe = false
                atTop = result == "true"
            }
        })
    }
}
