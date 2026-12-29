package kr.bjj_oss.webview

import android.net.ConnectivityManager
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import android.view.View
import android.view.ViewGroup
import android.webkit.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.UUID

/** Activity/composition owned. Never keep this object in a ViewModel or application singleton. */
@SuppressLint("SetJavaScriptEnabled")
class WebViewPage(
    context: Context,
    val policy: WebUrlPolicy,
    initialUrl: String,
    debug: Boolean,
    private val onMessage: (WebViewPage, Long, WebMessage) -> Unit,
    private val onDocumentEnded: (WebViewPage) -> Unit,
    private val onExternalUrl: (String) -> Unit,
    private val onChooseFile: (WebViewPage, Long, ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams) -> Unit,
    // 임시 대응: OPEN_SUBVIEW 생성 경로에서만 true를 전달한다. 루트/직접 진입은 기존 계약 유지.
    val initializeBridgeOnPageFinished: Boolean = false,
    // 공개 약관 열람은 로그인/토큰 브리지와 READY 협상 없이 문서 로드만 수행한다.
    private val bridgeEnabled: Boolean = true,
    val detail: Boolean = true,
    private val home: Boolean = false,
    private val onLoadResult: (WebViewPage, Long, String) -> Unit = { _, _, _ -> },
) {
    val document = WebDocument(UUID.randomUUID().toString())
    var loading by mutableStateOf(true); private set
    var failure by mutableStateOf<WebLoadFailure?>(null); private set
    val failed get() = failure != null
    var backGuard by mutableStateOf(false); private set
    var canGoBack by mutableStateOf(false); private set
    var currentUrl by mutableStateOf(initialUrl); private set
    var topGlass by mutableStateOf(false); private set
    var sheetDimmed by mutableStateOf(false); private set
    private var headerPixels = 0
    var headerTint by mutableStateOf<Int?>(null); private set
    var sheetOpen by mutableStateOf(false); private set
    // 이 인스턴스가 복구 후 첫 로드를 마쳤는지는 이후 문서 이동이나 종료 정리에도 보존한다.
    var hasCompletedLoad = false
        private set
    private var finishedDocument = false
    private var pullRequest: PullRequest? = null
    var loadingFromPull by mutableStateOf(false); private set
    private class PullRequest(val url: String, val complete: (Boolean) -> Unit) {
        var issued = false
        var redirect: String? = null
        var generation: Long? = null
        val marker = UUID.randomUUID().toString()
    }

    private var lastScrollToTopToken: Long = 0
    private val handler = Handler(Looper.getMainLooper())
    private var readyBinding = false
    // 웹 READY 검사 도중 pageFinished가 도착해도 보조 초기화 기회를 잃지 않도록 보관한다.
    private var pendingFinishedBinding = false
    private var disposed = false
    private var rendererGone = false
    private var pendingBack = false
    private var loadStartedAt: Long? = null

    /**
     * 마지막 로드 실패의 코드. 오류 화면 기록(error_shown webview_load)에 싣는다. iOS WebLoadFailure와 같은 모양:
     * HTTP 4xx · 5xx는 `HTTP_502`, 시간 초과는 `TIMEOUT`, 렌더러 종료는 `PROCESS_TERMINATED`, 그 밖은 WebView 오류 코드(`-2` 등).
     */
    var failureCode: String? = null
        private set

    private fun finishMeasurement(result: String) {
        val start = loadStartedAt ?: return
        loadStartedAt = null
        onLoadResult(this, android.os.SystemClock.elapsedRealtime() - start, result)
    }

    private var loaded = false
    private var resumed = true
    private var visible = true
    private var bottomContentInset: Int? = null
    private var postSafeArea: Pair<Int, Int>? = null
    private var deviceBottomInset: Int = 0
    private val scrollView = RootScrollWebView(context)
    private val originalOverscroll = scrollView.overScrollMode
    val view: WebView get() = scrollView

    private val frameAwareBridge = bridgeEnabled &&
        WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)

    init {
        require(policy.isTrustedDocument(initialUrl))
        WebView.setWebContentsDebuggingEnabled(debug)
        view.settings.apply {
            if (bridgeEnabled) {
                val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
                userAgentString = "$userAgentString OSSApp/$version (Android)"
            }
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = true
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(!bridgeEnabled)
            useWideViewPort = true
            loadWithOverviewMode = true
            safeBrowsingEnabled = true
        }
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(view, false)
        }
        view.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
            if (right - left != oldRight - oldLeft) applyBottomContentInset()
            scrollView.reportPosition()
        }
        if (frameAwareBridge && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            val capabilities = buildList {
                add("ANALYTICS_EVENT")
                add("COMPETITION_ALERTS_ENABLED")
                add("CONTENT_ALERTS_ENABLED")
                if (detail || !home) add("OPEN_COMPETITION_RECORD")
                if (detail) {
                    add("PICK_PHOTOS")
                    add("OPEN_HOME_FEED")
                } else {
                    add("SET_SHEET_OPEN")
                    add("SET_TOP_GLASS")
                }
                if (!detail) add(if (home) "HOME_HEADER_TINT" else "COMPETITION_HEADER_TINT")
            }.joinToString(prefix = "[", postfix = "]") { BridgeCodec.literal(it) }
            WebViewCompat.addDocumentStartJavaScript(view,
                """if (window === window.top) {
                    window.AppBridgeCapabilities = $capabilities;
                    const send = window.AppBridge.postMessage.bind(window.AppBridge);
                    window.AppBridge.postMessage = body => send(typeof body === "string" ? body : JSON.stringify(body));
                }""", setOf(policy.origin))
        }
        if (frameAwareBridge) {
            WebViewCompat.addWebMessageListener(view, "AppBridge", setOf(policy.origin)) { _, data, origin, mainFrame, _ ->
                if (mainFrame && policy.isTrustedDocument(origin.toString()) && data.type == WebMessageCompat.TYPE_STRING) {
                    data.data?.let { receive(it, document.generation) }
                }
            }
        }
        view.webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(v: WebView, dialog: Boolean, gesture: Boolean, result: android.os.Message): Boolean {
                if (bridgeEnabled || !gesture || disposed) return false
                val transport = result.obj as? WebView.WebViewTransport ?: return false
                // onCreateWindow에는 목적지 URL이 없다. 새 창 요청을 임시 WebView에 연결해
                // 첫 탐색에서 주소만 확인하고, 임시 창의 네트워크·파일 접근은 차단한다.
                val popup = WebView(v.context)
                popup.settings.apply {
                    blockNetworkLoads = true
                    allowFileAccess = false
                    allowContentAccess = false
                }
                var closed = false
                fun closePopup() {
                    if (!closed) { closed = true; popup.destroy() }
                }
                popup.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        // 새 창의 탐색 콜백은 늦게 올 수 있다. 원래 화면이 여전히 보일 때만
                        // 허용된 문서를 원래 WebView에 로드하거나 외부 링크를 화면에 위임한다.
                        if (!closed && !disposed && visible && request.isForMainFrame) {
                            val url = request.url.toString()
                            if (policy.isTrustedDocument(url)) {
                                v.loadUrl(url)
                            } else if (request.url.scheme in setOf("http", "https", "mailto", "tel")) {
                                onExternalUrl(url)
                            }
                        }
                        popup.post { closePopup() }
                        return true
                    }
                }
                transport.webView = popup
                result.sendToTarget()
                // 새 창이 탐색 요청을 보내지 않아도 임시 WebView가 남지 않게 한다.
                Handler(Looper.getMainLooper()).postDelayed({ closePopup() }, 2000)
                return true
            }
            override fun onShowFileChooser(v: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
                if (!isCurrent(document.generation) || !visible) { callback.onReceiveValue(null); return true }
                onChooseFile(this@WebViewPage, document.generation, callback, params)
                return true
            }
            override fun onPermissionRequest(request: PermissionRequest) { request.deny() }
            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean = true
        }
        view.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                val pull = pullRequest
                if (request.isForMainFrame && pull?.issued == true) {
                    if (request.isRedirect && policy.isTrustedDocument(url)) pull.redirect = url
                    else if (pull.generation != null || pull.url != url || request.hasGesture()) finishPull(false)
                }
                if (policy.isTrustedDocument(url)) return false
                // 사용자가 현재 화면에서 시작한 최상위 탐색만 외부 앱을 열 수 있다.
                // iframe 탐색이나 사용자 제스처 없는 리디렉션은 여기서 소비한다.
                if (!disposed && visible && request.isForMainFrame && request.hasGesture() &&
                    (request.url.scheme in setOf("mailto", "tel") || policy.isExternalWebUrl(url) || (!bridgeEnabled && request.url.scheme in setOf("http", "https"))))
                    onExternalUrl(url)
                return true
            }
            override fun onPageStarted(v: WebView, url: String?, favicon: Bitmap?) {
                val request = pullRequest
                if (request != null) {
                    val startsReload = request.issued && request.generation == null && request.url == url
                    val followsRedirect = request.issued && url != null && request.redirect == url
                    if (!startsReload && !followsRedirect) finishPull(false)
                    request.redirect = null
                }
                if (document.generation > 0) loadStartedAt = null
                loadingFromPull = pullRequest != null
                endDocument(keepHomeTint = home && loadingFromPull)
                pullRequest?.generation = document.generation
                if (!policy.isTrustedDocument(url)) {
                    v.stopLoading()
                    v.settings.javaScriptEnabled = false
                    fail()
                    return
                }
                currentUrl = requireNotNull(url)
                loading = true
                failure = null
                val generation = document.generation
                handler.postDelayed({
                    val waiting = if (bridgeEnabled) !document.ready else loading
                    if (document.matches(generation) && waiting) fail()
                }, READY_TIMEOUT_MS)
            }
            override fun onPageFinished(v: WebView, url: String?) {
                if (url == null || url != v.url || !policy.isTrustedDocument(url) || failed) return
                hasCompletedLoad = true
                val request = pullRequest
                val generation = document.generation
                handler.postDelayed({ if (document.matches(generation)) loadStartedAt = null }, 10_000)
                if (request != null && request.generation == generation) {
                    // WebViewClient has no navigation handle. A late same-URL finish must also
                    // see a complete, replacement DOM, never the marked document being reloaded.
                    v.evaluateJavascript("""document.readyState === 'complete' &&
                        window.__ossPullLeaving !== '${request.marker}'""") { ready ->
                        if (pullRequest === request && isCurrent(generation) && v.url == url && ready == "true") {
                            finishedDocument = true
                            finishPull(true)
                        }
                    }
                } else if (request == null) finishedDocument = true
                applyBottomContentInset()
                if (!bridgeEnabled) {
                    v.scrollTo(0, 0)
                    handler.postDelayed({
                        if (isCurrent(generation) && !failed) loading = false
                    }, 300)
                    return
                }
                loading = false
                // 페이지 완료는 웹 처리기 준비의 보장이 아니다. 허용된 현재 문서에서만
                // 공통 준비 검사를 시도하며, 성공한 READY를 다시 실행하거나 인증을 재전송하지 않는다.
                if (!initializeBridgeOnPageFinished || document.ready) return
                if (readyBinding) pendingFinishedBinding = true
                else tryInitializeBridge(document.generation)
            }
            override fun doUpdateVisitedHistory(v: WebView, url: String?, isReload: Boolean) {
                canGoBack = v.canGoBack()
                if (policy.isTrustedDocument(url)) currentUrl = requireNotNull(url)
            }
            override fun onReceivedError(v: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (!request.isForMainFrame || !relevantError(request.url.toString())) return
                val code = error.errorCode
                val timeout = code == WebViewClient.ERROR_TIMEOUT
                val kind = classifyWebError(code) {
                    context.getSystemService(ConnectivityManager::class.java)?.hasInternetNetwork() == false
                }
                fail(if (timeout) "timeout" else "fail", if (timeout) "TIMEOUT" else code.toString(), kind)
            }
            override fun onReceivedHttpError(v: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                if (request.isForMainFrame && relevantError(request.url.toString())) fail(code = "HTTP_${response.statusCode}")
            }
            override fun onReceivedSslError(v: WebView, handler: SslErrorHandler, error: SslError) {
                handler.cancel()
                if (relevantError(error.url)) fail(code = WebViewClient.ERROR_FAILED_SSL_HANDSHAKE.toString())
            }
            override fun onRenderProcessGone(v: WebView, detail: RenderProcessGoneDetail): Boolean {
                // endDocument가 문서의 이탈 가드를 초기화하기 전에 작성 중이었는지 보존한다.
                val termination = WebLoadFailure.RendererGone(backGuard)
                failureCode = "PROCESS_TERMINATED"
                finishMeasurement("fail")
                endDocument()
                finishPull(false)
                rendererGone = true
                (v.parent as? ViewGroup)?.removeView(v)
                v.destroy()
                failure = termination
                loading = false
                return true
            }
        }
    }

    private fun relevantError(url: String?): Boolean {
        val request = pullRequest ?: return bridgeEnabled || url == currentUrl || url == view.url
        return request.issued && url != null &&
            (url == currentUrl || url == view.url || url == request.redirect)
    }

    fun setPullListener(listener: WebPullListener?) {
        if (disposed || rendererGone) return
        scrollView.pull.listener = listener
        view.overScrollMode = if (listener == null) originalOverscroll else View.OVER_SCROLL_NEVER
    }

    val canReloadForPull get() = visible && !disposed && !rendererGone && finishedDocument &&
        !loading && !failed && !backGuard && !sheetOpen && pullRequest == null

    /** Reload this entry in place. Bind completion to its replacement main document. */
    fun reloadForPull(onFinished: (Boolean) -> Unit) {
        if (!canReloadForPull) { onFinished(false); return }
        val url = view.url ?: currentUrl
        if (!policy.isTrustedDocument(url)) { onFinished(false); return }
        val request = PullRequest(url, onFinished)
        val previous = document.generation
        pullRequest = request
        handler.postDelayed({
            if (pullRequest === request && request.generation == null) finishPull(false)
        }, READY_TIMEOUT_MS)
        view.evaluateJavascript("window.__ossPullLeaving = '${request.marker}'") {
            if (pullRequest !== request) return@evaluateJavascript
            if (!isCurrent(previous) || !visible || backGuard || sheetOpen || (view.url ?: currentUrl) != url) {
                finishPull(false)
            } else {
                request.issued = true
                if (view.url == null) view.loadUrl(url) else view.reload()
            }
        }
    }

    private fun finishPull(success: Boolean) {
        val request = pullRequest ?: return
        pullRequest = null
        request.complete(success)
    }

    fun load() {
        if (loaded || disposed) return
        loaded = true
        loadStartedAt = android.os.SystemClock.elapsedRealtime()
        view.loadUrl(currentUrl)
    }

    /** 실제 버튼 높이(px)를 웹 문서의 스크롤 가능한 끝 여백으로 반영한다. 메인 스레드 전용. */
    fun setBottomContentInset(pixels: Int) {
        check(Looper.myLooper() == Looper.getMainLooper())
        val inset = pixels.coerceAtLeast(0)
        if (bottomContentInset == inset) return
        bottomContentInset = inset
        applyBottomContentInset()
    }

    /** 보고 대상은 현재 루트만 연결한다. 상세/비활성 문서는 도크 방향을 변경하지 않는다. */
    fun reportRootScroll(callback: ((Float, Float, Boolean) -> Unit)?) {
        // 도크 숨김/맨 위로를 위한 위치 보고만 수행한다. 글래스용 재렌더링은 연결하지 않는다.
        scrollView.report = callback
        if (callback != null) scrollView.reportPosition()
    }

    /** 루트는 네이티브 헤더 아래라 top=0. 기기 영역 B와 도크 예약 R을 합산하지 않는다. */
    fun setDeviceBottomInset(pixels: Int) {
        if (deviceBottomInset == pixels.coerceAtLeast(0)) return
        deviceBottomInset = pixels.coerceAtLeast(0)
        applyBottomContentInset()
    }

    /** 매번 증가하는 명령 번호를 소비한다. 탭 재선택은 문서 reload/refresh가 아니다. */
    fun scrollToTop(token: Long) {
        if (token == 0L || token == lastScrollToTopToken) return
        lastScrollToTopToken = token
        if (!disposed && !rendererGone && !failed) scrollView.scrollToDocumentTop()
    }

    fun setHeaderObscured(pixels: Int) {
        if (pixels == headerPixels) return
        headerPixels = pixels
        applyBottomContentInset()
    }

    /** 글 상세의 viewport는 시스템 바 뒤까지 이어진다. 헤더와 댓글 입력창만 웹에서
     * 안쪽에 배치하도록 실제 픽셀을 CSS 픽셀로 변환한다. 도크용 body 끝 여백은 만들지 않는다. */
    fun setPostSafeArea(top: Int, bottom: Int) {
        if (disposed || rendererGone) return
        val area = top to bottom
        if (postSafeArea == area) return
        postSafeArea = area
        applyBottomContentInset()
    }

    private fun applyBottomContentInset() {
        if (bottomContentInset == null && postSafeArea == null) return
        if (view.width == 0 || !isCurrent(document.generation) || failed) return
        // AndroidView 바깥 padding은 viewport만 줄인다. DOM 끝에 여백을 두어 버튼 아래까지
        // 본문이 이어지면서 마지막 문단은 버튼 위로 스크롤할 수 있게 한다. 기존 body 스타일은 보존한다.
        view.evaluateJavascript("""(() => {
            if (location.origin !== ${BridgeCodec.literal(policy.origin)} || !document.body) return;
            const scale = window.innerWidth / ${view.width};
            const style = document.documentElement.style;
            style.setProperty('--app-safe-area-inset-top',
                (${postSafeArea?.first ?: (if (home) headerPixels else 0)} * scale) + 'px');
            style.setProperty('--app-safe-area-inset-bottom',
                (${postSafeArea?.second ?: deviceBottomInset} * scale) + 'px');
            if (${bottomContentInset == null}) return;
            // A node appended during hydration can precede the asynchronously mounted page.
            // A generated last child stays after the content regardless of DOM insertion order.
            if (!document.getElementById('__ossNativeBottomInsetStyle')) {
                const style = document.createElement('style');
                style.id = '__ossNativeBottomInsetStyle';
                style.textContent = 'body::after { content:""; display:block; clear:both; flex-shrink:0;' +
                    'pointer-events:none; height:var(--oss-native-bottom-space,0px); }';
                document.head.appendChild(style);
            }
            document.documentElement.style.setProperty('--app-header-obscured-top',
                (${headerPixels} * window.innerWidth / ${view.width}) + 'px');
            const height = ${bottomContentInset ?: 0} * scale;
            // 도크 예약 높이와 기기 safe-area는 서로 다른 값이다. 웹 FAB는 전자를 사용할 수 있다.
            document.documentElement.style.setProperty('--app-tab-bar-reserved-height', height + 'px');
            document.documentElement.style.setProperty('--oss-native-bottom-space', height + 'px');
        })();""".trimIndent(), null)
    }

    fun isCurrent(generation: Long): Boolean = !disposed && !rendererGone &&
        document.matches(generation) && policy.isTrustedDocument(view.url ?: currentUrl)

    fun send(generation: Long, message: NativeMessage) {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (!isCurrent(generation) || failed) return
        if (document.enqueue(generation, message)) flush()
    }

    private fun flush() {
        if (!isCurrent(document.generation)) return
        document.drain(visible = visible && resumed).forEach { message ->
            view.evaluateJavascript(BridgeCodec.script(policy.origin, document.key, message)) { delivered ->
                if (delivered != "true") android.util.Log.w("WebBridge", "Delivery skipped: ${message.type}")
            }
        }
    }

    /**
     * 홈·대회 루트에서 웹이 SET_SHEET_OPEN으로 알린 시트가 뒤로 입력을 받을 수 있는지 판단한다.
     * 닫힘 애니메이션에서는 딤이 먼저 사라져 [sheetDimmed]가 false여도 [sheetOpen]은 true다.
     * 마지막 시트가 내려가 웹이 open=false를 알릴 때까지 앱이 뒤로 입력을 계속 소비한다.
     */
    val hasOpenRootSheet: Boolean
        get() = !detail && !failed && !loading && sheetOpen

    /**
     * 루트 시트가 열렸거나 서브뷰의 BACK_GUARD가 켜져 있으면 웹에 BACK_PRESSED를 요청한다.
     * 루트에서는 웹이 맨 위 시트를 골라 닫는다. true는 앱이 이번 뒤로 입력을 소비했다는 뜻이므로,
     * 웹의 닫기 처리가 늦거나 응답이 없어도 호출자는 히스토리 이동이나 서브뷰 닫기를 이어서 수행하지 않는다.
     */
    fun requestBack(): Boolean {
        if (!hasOpenRootSheet && (failed || loading || !document.ready || !document.backGuard)) return false
        if (!pendingBack) {
            pendingBack = true
            send(document.generation, NativeMessage.back)
            // 같은 문서에서 1초 안에 다시 누른 뒤로도 소비하되 이벤트는 한 번만 보낸다.
            // 그사이 문서가 바뀌면 이전 타이머가 새 문서의 중복 방지 상태를 해제하지 않도록 한다.
            val generation = document.generation
            handler.postDelayed({ if (document.matches(generation)) pendingBack = false }, 1000)
        }
        return true
    }

    /**
     * 부모 WebView를 파기하지 않고 표시 여부만 바꾼다. GONE은 숨겨진 문서의 터치와
     * 접근성 노출을 막으며, 복귀 시 같은 인스턴스를 다시 표시하여 DOM/히스토리를 보존한다.
     * onPause는 JavaScript 완전 정지가 아니다. 모든 WebView의 타이머를 멈추는
     * pauseTimers를 호출하면 새 자식까지 멈추므로 여기서는 사용하지 않는다.
     */
    fun setVisible(value: Boolean, resumed: Boolean) {
        if (disposed || rendererGone) return
        visible = value
        this.resumed = resumed
        view.visibility = if (value) View.VISIBLE else View.GONE
        if (value && resumed) { view.onResume(); flush() } else view.onPause()
    }

    fun destroy() {
        if (disposed) return
        disposed = true
        scrollView.pull.listener = null
        finishPull(false)
        scrollView.clearScrollReporting()
        onDocumentEnded(this)
        document.destroy()
        handler.removeCallbacksAndMessages(null)
        if (!rendererGone) {
            view.stopLoading()
            removeBridge()
            view.webChromeClient = null
            (view.parent as? ViewGroup)?.removeView(view)
            view.destroy()
        }
    }

    private fun endDocument(keepHomeTint: Boolean = false) {
        finishedDocument = false
        if (!keepHomeTint) headerTint = null
        topGlass = false
        sheetDimmed = false
        headerPixels = 0
        scrollView.pull.cancel()
        sheetOpen = false
        onDocumentEnded(this)
        document.start()
        backGuard = false
        canGoBack = false
        readyBinding = false
        pendingFinishedBinding = false
        pendingBack = false
    }

    private fun fail(result: String = "fail", code: String? = null, kind: WebLoadFailure = WebLoadFailure.Other) {
        if (disposed || failed) return
        failureCode = code
        finishMeasurement(result)
        finishPull(false)
        endDocument()
        failure = kind
        loading = false
    }

    /**
     * 웹 READY와 선택적 pageFinished fallback이 공유하는 초기화 경로(메인 스레드 전용).
     * 문서 세대가 바뀌면 늦게 도착한 JS 결과를 버린다. readyBinding은 동시 실행을,
     * document.ready는 성공 후 인증 전달/큐 전송의 반복을 막는다.
     *
     * fallback 대상에서 수신 함수만 아직 없으면 fail()로 문서를 종료하지 않는다.
     * 그래야 뒤에 오는 pageFinished 또는 웹 READY가 다시 시도할 수 있다. 반복 타이머는
     * 추가하지 않으며 기존 20초 READY 제한이 최종 실패를 처리한다. origin 불일치나
     * 스크립트 오류 및 HTTP/SSL 오류를 복구 대상으로 취급하지 않는다.
     */
    private fun tryInitializeBridge(generation: Long) {
        if (!isCurrent(generation) || failed || document.ready || readyBinding) return
        readyBinding = true
        val script = """(() => {
            if (location.origin !== ${BridgeCodec.literal(policy.origin)}) return false;
            if (typeof window.WebBridge?.receive !== "function") return "receiver_missing";
            window.__ossNativeDocument = ${BridgeCodec.literal(document.key)};
            return true;
        })();""".trimIndent()
        view.evaluateJavascript(script) { result ->
            if (!isCurrent(generation) || failed) return@evaluateJavascript
            readyBinding = false
            val retryAfterFinished = pendingFinishedBinding
            pendingFinishedBinding = false
            if (result != "true") {
                if (initializeBridgeOnPageFinished && result == "\"receiver_missing\"") {
                    // READY 검사 중 수신한 pageFinished를 최대 한 번 소비한다. 실패 시
                    // 무한 재귀/폴링하지 않고 다음 웹 READY 또는 기존 timeout을 기다린다.
                    if (retryAfterFinished) tryInitializeBridge(generation)
                } else fail()
                return@evaluateJavascript
            }
            if (document.markReady()) {
                onMessage(this@WebViewPage, generation, WebMessage.Ready)
                flush()
            }
        }
    }

    private fun removeBridge() {
        if (frameAwareBridge) WebViewCompat.removeWebMessageListener(view, "AppBridge")
    }

    private fun receive(raw: String, generation: Long) {
        if (!isCurrent(generation) || failed) return
        val message = BridgeCodec.decode(raw) ?: return
        when (message) {
            WebMessage.PageReady -> { finishMeasurement("ok"); loading = false; return }
            WebMessage.Ready -> {
                tryInitializeBridge(generation)
                return
            }
            is WebMessage.OpenCompetitionRecord, is WebMessage.OpenUserProfile -> if (!visible) return
            is WebMessage.BackGuard -> {
                if (!detail) return
                document.backGuard = message.enabled
                backGuard = message.enabled
            }
            is WebMessage.HeaderTint -> if (!detail && home == message.home) headerTint = message.color
            is WebMessage.TopGlass -> if (!detail) topGlass = message.active
            is WebMessage.SheetOpen -> if (!detail) { sheetOpen = message.open; sheetDimmed = message.dimmed }
            else -> Unit
        }
        onMessage(this, generation, message)
    }

    companion object { private const val READY_TIMEOUT_MS = 20_000L }
}

@Composable
fun WebPageView(page: WebViewPage, visible: Boolean, modifier: Modifier = Modifier) {
    val owner = LocalLifecycleOwner.current
    DisposableEffect(page, owner, visible) {
        val observer = LifecycleEventObserver { _, _ ->
            page.setVisible(visible, owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    AndroidView(factory = { page.view }, modifier = modifier, update = {
        page.setVisible(visible, owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    })
    LaunchedEffect(page) { page.load() }
}
