package kr.bjj_oss.web

import android.net.ConnectivityManager
import android.content.Context
import android.net.Uri
import android.view.inputmethod.InputMethodManager
import kr.bjj_oss.model.ProfileChange
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import androidx.compose.runtime.*
import kr.bjj_oss.model.AppErrorKind
import kr.bjj_oss.model.AppResult
import kr.bjj_oss.webview.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal class ReplyTarget(val page: WebViewPage, val generation: Long) {
    val key get() = "${page.document.id}:$generation"
    fun send(message: NativeMessage) = page.send(generation, message)
    fun alive() = page.isCurrent(generation)
}
internal sealed interface WebSurface {
    val target: ReplyTarget
    class Confirm(override val target: ReplyTarget, val request: ConfirmRequest) : WebSurface
    class Select(override val target: ReplyTarget, val request: SelectRequest) : WebSurface
    /** [record]: 비로그인으로 누른 '내 기록에 남기기'. iOS는 안내 없이 바로 로그인 모달을 열어 로그인 안내로 세지 않는다. */
    class Login(override val target: ReplyTarget, val reason: String?, val analyticsReason: String? = reason, val record: Boolean = false) : WebSurface
}

/** 웹 화면이 연 로그인 모달의 입구 · 이유(login_start · login · sign_up의 from, login_start의 reason). */
data class WebLoginEntry(val from: String = "web_modal", val reason: String? = null)

val LocalWebLoginEntry = staticCompositionLocalOf { WebLoginEntry() }

/** 로그인 안내 이유(사전 "로그인 안내"). 웹이 보낸 값은 이 목록에 있는 것만 싣는다(iOS LoginReason). */
internal val LOGIN_REASONS = setOf(
    "write", "comment", "reply", "like", "save", "vote", "interest", "interest_filter", "alert",
    "info_report", "record", "report", "block", "my_tab", "profile", "session_expired",
)
internal class FileRequest(val target: ReplyTarget, val callback: ValueCallback<Array<Uri>>, val multiple: Boolean, val limit: Int = if (multiple) 3 else 1)
internal class WebEntry(val page: WebViewPage, val presentation: String, startOffscreen: Boolean) {
    // 0은 제자리, 1은 오른쪽 한 화면 밖이다. 같은 entry에서 방향만 바꿔
    // 진입 도중 Back을 눌러도 현재 위치에서 자연스럽게 돌아간다.
    val slide = androidx.compose.animation.core.Animatable(if (startOffscreen) 1f else 0f)
    var closing by mutableStateOf(false)
    var autoRetried = false
    var recoveringRenderer = false
}

/** Composition-owned orchestration; the data layer owns tokens and HTTP. */
internal class WebHostController(
    private val context: Context,
    val policy: WebUrlPolicy,
    private val rootUrl: String,
    private val initialUrl: String,
    private val model: WebViewModel,
    private val scope: CoroutineScope,
    private val external: (String) -> Unit,
    private val share: (String, String?) -> Unit,
    private val openHome: (String) -> Unit,
    private val notificationPermission: (String, (Boolean) -> Unit) -> Unit,
    private val contentCreated: (ContentCreatedKind, () -> Boolean) -> Unit,
    private val chooseFile: (FileRequest) -> Unit,
    private val openCompetition: (WebMessage.OpenCompetitionRecord) -> Unit,
    private val openProfile: (WebMessage.OpenUserProfile, fromScreen: String?) -> Unit,
    private val closeInitialSubview: (() -> Unit)? = null,
    // 대회 탭은 홈 피드로 보낼 때 쌓인 화면을 닫는다(iOS AppTabFeature+HomeFeed). 홈 탭은 홈 웹이 직접 닫는다.
    private val closeStackOnHomeFeed: Boolean = false,
) {
    val entries = mutableStateListOf<WebEntry>()
    private val pendingLoads = mutableMapOf<WebViewPage, Long>()
    var backDestination: WebViewPage? = null
        private set
    val screens = mutableStateMapOf<WebViewPage, WebMessage.Analytics>()
    val top get() = entries.lastOrNull()?.page
    var rootPath by mutableStateOf(rootUrl.removePrefix(policy.origin)); private set
    var preparing by mutableStateOf(true); private set
    var preparationFailure by mutableStateOf<WebLoadFailure?>(null); private set
    val preparationFailed get() = preparationFailure != null
    var preparationAutoRetried = false; private set
    var surface by mutableStateOf<WebSurface?>(null); private set
    var loginVisible by mutableStateOf(false); private set
    var fileRequest by mutableStateOf<FileRequest?>(null); private set
    var loginEntry by mutableStateOf(WebLoginEntry()); private set
    private val loginTargets = linkedMapOf<String, ReplyTarget>()
    private var nativeLoginTarget: ReplyTarget? = null
    private val lastTokens = mutableMapOf<String, String?>()
    private val refreshing = mutableSetOf<String>()
    private var preparedRevision: Long? = null
    private var token: String? = null
    private var disposed = false
    private var initialSubviewClosed = false
    private var openingProfile: Job? = null
    private var preparation: Job? = null
    private var surfaceTimeout: Job? = null
    var suppressLoginPrompt: Boolean = false
    // 본문 보존은 비활성 문서에 화면 전환 권한을 주는 뜻이 아니다. Route가 표시 상태를 전달한다.
    var active: Boolean = true

    fun prepare(automatic: Boolean = false) {
        preparationAutoRetried = automatic
        preparing = true
        preparationFailure = null
        preparation?.cancel()
        preparation = scope.launch {
            val revision = model.revision()
            val result = model.prepare()
            if (disposed || model.revision() != revision) return@launch
            preparing = false
            when (result) {
                is AppResult.Success -> {
                    preparedRevision = revision
                    token = result.data
                    if (entries.isEmpty()) {
                        open(rootUrl)
                        if (initialUrl != rootUrl) open(initialUrl)
                    }
                }
                is AppResult.Failure -> {
                    val error = result.error
                    val connection = error.kind == AppErrorKind.NETWORK && !error.timedOut &&
                        (error.hostLookupFailed || context.getSystemService(ConnectivityManager::class.java)?.hasInternetNetwork() == false)
                    preparationFailure = if (connection) WebLoadFailure.Connection else WebLoadFailure.Other
                }
            }
        }
    }

    suspend fun tokenRotated(revision: Long) {
        val access = model.token() ?: return
        if (disposed || revision != preparedRevision || revision != model.revision()) return
        token = access
        for (entry in entries) {
            val page = entry.page
            val target = ReplyTarget(page, page.document.generation)
            if (target.key in lastTokens && lastTokens[target.key] != access && target.key !in refreshing) {
                sendAuth(target, access)
            }
        }
    }

    fun sessionChanged(newAccessToken: String?) {
        // An anonymous web-initiated login must keep requireAuth's pending action alive.
        if (loginVisible && token == null && !newAccessToken.isNullOrBlank()) return
        if (newAccessToken.isNullOrBlank() && token != null) {
            entries.forEach { it.page.send(it.page.document.generation, NativeMessage.logout) }
        }
        resetPages()
        prepare()
    }

    fun retry(page: WebViewPage, automatic: Boolean = false, url: String = page.currentUrl, recoveringRenderer: Boolean = false) {
        val index = entries.indexOfFirst { it.page == page }
        if (index < 0) return
        if (entries[index].closing) return
        val style = entries[index].presentation
        // 다시 시도로 교체된 자식도 최초 OPEN_SUBVIEW의 보조 초기화 정책을 유지한다.
        val initializeOnFinished = page.initializeBridgeOnPageFinished
        entries.removeAt(index)
        page.destroy()
        entries.add(index, createEntry(url, style, initializeOnFinished, detail = index > 0).also {
            it.autoRetried = automatic
            it.recoveringRenderer = recoveringRenderer
        })
    }

    private fun createEntry(url: String, style: String, initializeOnFinished: Boolean = false, detail: Boolean = entries.isNotEmpty(), startOffscreen: Boolean = false): WebEntry = WebEntry(
        WebViewPage(context, policy, url, model.debuggingEnabled, ::message, ::documentEnded, external, ::file,
            initializeBridgeOnPageFinished = initializeOnFinished, detail = detail, onLoadResult = ::loadResult, home = !detail && rootUrl == policy.origin + "/"), style, startOffscreen,
    )

    private fun open(url: String, style: String = "push", initializeOnFinished: Boolean = false) {
        if (!policy.isTrustedDocument(url) || entries.size >= 8) return
        // 부모 page에는 loadUrl/reload를 호출하지 않는다. 새 entry가 자신만의 WebView,
        // 문서 ID, READY 상태와 응답 큐를 가지며 기존 부모는 entries 안에 그대로 남는다.
        // 실제 최초 로드는 WebPageView의 LaunchedEffect(page)가 한 번 수행한다.
        if (entries.lastOrNull()?.closing == true) return
        val slideIn = active && entries.isNotEmpty() && android.animation.ValueAnimator.areAnimatorsEnabled()
        entries.add(createEntry(url, style, initializeOnFinished, startOffscreen = slideIn))
    }

    /** 네이티브 루트 액션도 기존 OPEN_SUBVIEW 생성/브리지 초기화 경로를 사용한다. */
    fun openNativeSubview(path: String?) {
        if (!active || top?.sheetDimmed == true) return
        if (path == "/community/notifications" && token.isNullOrBlank()) return
        // 첫 클릭이 자식을 추가하면 size가 즉시 바뀌므로 연속 클릭도 중복 push하지 않는다.
        if (disposed || preparing || preparationFailed || entries.size != 1 ||
            loginVisible || surface != null || fileRequest != null) return
        val page = top ?: return
        if (!page.failed && page.backGuard) return
        val url = policy.resolveScreenPath(path) ?: return
        open(url, initializeOnFinished = true)
    }

    /**
     * OS 푸시 클릭도 부모를 보존하는 기존 자식 생성 경로를 사용한다. 준비/로그인/작성 보호
     * 중에는 false를 반환해 앱의 pending 클릭을 유지한다. 같은 커뮤니티 상세는 현재 위치에서 교체하되 로딩·입력 중에는 클릭만 소비한다. 최대 스택에서도 클릭을 잃지 않고 보류한다.
     */
    fun openPushDetail(path: String, imeVisible: Boolean): Boolean {
        if (disposed || preparing || preparationFailed || loginVisible || surface != null || fileRequest != null) return false
        if (entries.lastOrNull()?.closing == true) return false
        val page = top ?: return false
        val url = policy.resolveScreenPath(path) ?: return false
        val contentPath = Uri.parse(url).encodedPath
        if (contentPath != null && Regex("/community/(?:balance/)?[1-9][0-9]*").matches(contentPath) &&
            Uri.parse(page.currentUrl).encodedPath == contentPath) {
            // 로딩·작성 중인 문서는 건드리지 않고 클릭을 소비해 키보드가 닫힌 뒤에도 초안이 사라지지 않게 한다.
            if (page.loading || imeVisible) return true
            if (!page.failed && page.backGuard) return false
            // 같은 스택 위치의 문서를 푸시 주소로 교체한다. Back으로 이전 댓글 강조 상태가 되살아나지 않는다.
            retry(page, url = url)
            return true
        }
        if (!page.failed && page.backGuard) return false
        if (page.currentUrl == url) return true
        if (entries.size >= 8) return false
        open(url, initializeOnFinished = true)
        return true
    }

    /** 루트 탭은 push가 아니다. 문서를 교체해 탭 클릭 이력을 Back 스택에 쌓지 않는다. */
    fun showHomeFeed(path: String) {
        if (preparing || entries.isEmpty()) return
        closeToRoot()
        selectRootPath(path)
    }

    /** 첫 entry만 남긴다. 첫 문서는 다시 불러오지 않아 목록 스크롤이 그대로다. */
    private fun closeToRoot() {
        while (entries.size > 1) entries.removeAt(entries.lastIndex).page.destroy()
    }

    fun selectRootPath(path: String) {
        if (disposed || preparing || preparationFailed || entries.size != 1 ||
            loginVisible || surface != null || fileRequest != null) return
        val page = top ?: return
        // BACK_GUARD는 탭 이동 승인 계약이 아니므로 보호 중인 문서를 임의로 버리지 않는다.
        if (!page.failed && page.backGuard) return
        val url = policy.origin + path
        if (!path.startsWith("/") || !policy.isTrustedDocument(url)) return
        if (rootPath == path && page.currentUrl == url && !page.failed) return
        val replacement = createEntry(url, "push", detail = false)
        entries[0] = replacement
        rootPath = path
        page.destroy()
    }

    /**
     * 네이티브 상단 버튼과 시스템 Back의 공통 탐색 경로. IME 처리는 Route가 먼저 수행한다.
     * BACK_GUARD가 처리 중이면 웹 응답을 기다리며 goBack/pop을 중복 실행하지 않는다.
     * 정상 문서는 자신의 브라우저 히스토리를 먼저 소비하고, 없을 때만 서브 화면을 닫는다.
     * 실패/renderer 종료 문서는 WebView 메서드 호출 대신 닫아 부모로 복귀할 수 있게 한다.
     */
    fun back() {
        if (entries.lastOrNull()?.closing == true) return
        if (surface != null) { dismissSurface(); return }
        if (loginVisible) { completeLogin(false); return }
        val page = top ?: return
        if (page.requestBack()) return
        if (!page.failed && page.view.canGoBack()) page.view.goBack()
        else if (entries.size > 1) close(page)
    }

    // 루트 시트는 브라우저 히스토리를 추가하지 않으므로 canGoBack이 false여도 BackHandler가 필요하다.
    // 여기와 requestBack()이 같은 hasOpenRootSheet를 사용해야 뒤로가 바깥의 탭 전환이나 앱 종료로 넘어가지 않는다.
    fun canHandleBack(): Boolean = surface != null || loginVisible || entries.size > 1 ||
        top?.let { it.hasOpenRootSheet || (!it.failed && it.backGuard) || it.canGoBack } == true

    private fun close(page: WebViewPage) {
        if (page != top || entries.size <= 1) return
        val entry = entries.last()
        if (entry.closing) return
        entry.closing = true
        if (!active || !android.animation.ValueAnimator.areAnimatorsEnabled()) finishClose(entry)
    }

    // 전환 완료 전에 세션 초기화나 홈 이동이 스택을 교체할 수 있다.
    // 닫기를 요청한 바로 그 entry가 여전히 맨 위일 때만 제거한다.
    fun finishClose(entry: WebEntry) {
        if (entries.lastOrNull() !== entry || !entry.closing) return
        val page = entry.page
        if (entries.size == 2 && closeInitialSubview != null) {
            if (!initialSubviewClosed) { initialSubviewClosed = true; closeInitialSubview.invoke() }
            return
        }
        // CLOSE_SUBVIEW는 웹이 명시적으로 닫기를 결정한 메시지이므로 히스토리와 무관하다.
        // 최상단 자식만 해제하며, 부모는 재로드 없이 같은 인스턴스로 다시 표시된다.
        entries.removeAt(entries.lastIndex)
        backDestination = top
        page.destroy()
    }

    private var pendingRecord: Pair<ReplyTarget, WebMessage.OpenCompetitionRecord>? = null

    private fun message(page: WebViewPage, generation: Long, message: WebMessage) {
        if (disposed) return
        val target = ReplyTarget(page, generation)
        if (!active || entries.lastOrNull()?.closing == true) {
            when (message) {
                is WebMessage.Login -> { target.send(NativeMessage.cancelled); return }
                is WebMessage.Confirm -> { target.send(NativeMessage.confirm(message.request.requestId, ConfirmResult.DISMISS)); return }
                is WebMessage.Select -> { target.send(NativeMessage.select(message.request.requestId)); return }
                is WebMessage.Open, is WebMessage.OpenCompetitionRecord, is WebMessage.OpenUserProfile, WebMessage.Close, is WebMessage.Share -> return
                else -> Unit // READY/세션 갱신은 보존된 문서의 기존 계약대로 처리한다.
            }
        }
        when (message) {
            WebMessage.CompetitionAlertsEnabled -> {
                model.competitionAlertsEnabled()
                if (active && page == top) notificationPermission("competition_alert") {}
            }
            is WebMessage.ContentCreated -> if (active && page == top && !token.isNullOrBlank()) {
                val revision = preparedRevision
                contentCreated(message.kind) {
                    active && !disposed && !token.isNullOrBlank() && preparedRevision == revision &&
                        !loginVisible && surface == null
                }
            }
            is WebMessage.Alerts -> {
                if (!message.content) model.competitionAlertsEnabled()
                val trigger = when {
                    !message.content -> "competition_alert"
                    Uri.parse(page.currentUrl).path.orEmpty().startsWith("/community/balance/") -> "balance_vote"
                    else -> "content_create"
                }
                notificationPermission(trigger) { enabled -> target.send(NativeMessage.alerts(message.content, message.requestId, enabled)) }
            }
            is WebMessage.HomeFeed -> if (page.detail && canOpenProfile(target)) {
                if (closeStackOnHomeFeed) closeToRoot()
                openHome(message.path)
            }
            is WebMessage.HeaderTint, is WebMessage.TopGlass -> Unit
            is WebMessage.Photos -> {
                if (!page.detail || message.limit <= 0 || !canOpenProfile(target)) {
                    target.send(NativeMessage.photos(message.requestId, emptyList()))
                } else {
                    val request = FileRequest(target, ValueCallback { uris ->
                        scope.launch {
                            val files = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                uris.orEmpty().mapNotNull { encodeWebPhoto(context, it) }
                            }
                            if (target.alive()) target.send(NativeMessage.photos(message.requestId, files))
                        }
                    }, message.limit > 1, message.limit)
                    fileRequest = request
                    chooseFile(request)
                }
            }
            is WebMessage.Analytics -> when {
                !model.analyticsEnabled.value -> Unit
                message.name == "screen_view" -> {
                    screens[page] = message
                    pendingLoads.remove(page)?.let { loadResult(page, it, "ok") }
                }
                message.name == "web_vital" || active && page == top -> model.recordWebEvent(message.name, message.parameters, message.integers)
                else -> Unit
            }
            WebMessage.PageReady -> Unit
            WebMessage.Ready -> {
                entries.firstOrNull { it.page === page }?.autoRetried = false
                if (target.key !in refreshing && target.key !in lastTokens) {
                    scope.launch {
                        val epoch = model.revision()
                        val result = model.validToken()
                        if (model.revision() == epoch && target.alive() && result is AppResult.Success) sendAuth(target, result.data)
                    }
                }
            }
            is WebMessage.Login -> {
                // 앱 만료 알럿이 열린 뒤 도착한 요청은 대기열에 넣기 전에 취소한다. 즉시 로그인 요청도 같은 규칙을 따른다.
                if (suppressLoginPrompt || page != top) { target.send(NativeMessage.cancelled); return }
                loginTargets[target.key] = target
                if (loginVisible || surface is WebSurface.Login) return
                if (surface != null) { loginTargets.remove(target.key); target.send(NativeMessage.cancelled); return }
                if (message.prompt) showSurface(WebSurface.Login(target, message.reason)) else startLogin()
            }
            WebMessage.Refresh -> if (refreshing.add(target.key)) scope.launch {
                val epoch = model.revision()
                val result = model.refresh(lastTokens[target.key] ?: token)
                refreshing.remove(target.key)
                if (disposed || model.revision() != epoch || !target.alive()) return@launch
                when (result) {
                    is AppResult.Success -> { token = result.data; sendAuth(target, result.data) }
                    is AppResult.Failure -> if (result.error.sessionExpired) target.send(NativeMessage.expired)
                }
            }
            WebMessage.Logout -> scope.launch {
                entries.forEach { it.page.send(it.page.document.generation, NativeMessage.logout) }
                model.logout()
            }
            is WebMessage.Open -> if (page == top && surface == null && !loginVisible) open(message.url, message.presentation, initializeOnFinished = true)
            WebMessage.Close -> close(page)
            is WebMessage.BackGuard -> Unit // Runtime updates this even before READY.
            is WebMessage.SheetOpen -> Unit // Runtime owns/reset the document-scoped sheet state.
            is WebMessage.OpenCompetitionRecord -> {
                if (!canOpenProfile(target) || openingProfile?.isActive == true) return
                openingProfile = scope.launch {
                    val loggedIn = model.isLoggedIn()
                    if (!canOpenProfile(target)) return@launch
                    if (loggedIn) openCompetition(message) else {
                        pendingRecord = target to message
                        showSurface(WebSurface.Login(target, null, analyticsReason = "record", record = true))
                    }
                }
            }
            is WebMessage.OpenUserProfile -> {
                if (!canOpenProfile(target) || openingProfile?.isActive == true) return
                context.getSystemService(InputMethodManager::class.java)
                    ?.hideSoftInputFromWindow(page.view.windowToken, 0)
                page.view.clearFocus()
                // 프로필을 연 화면(profile_view from). 웹은 누른 곳을 따로 알리지 않아 그 페이지가 알린 화면으로 정한다.
                val fromScreen = screens[page]?.parameters?.get("screen_name")
                openingProfile = scope.launch {
                    val needsLogin = message.isMe && !model.isLoggedIn()
                    if (!canOpenProfile(target)) return@launch
                    if (needsLogin) showSurface(WebSurface.Login(target, null, analyticsReason = "profile")) else openProfile(message, fromScreen)
                }
            }
            is WebMessage.Confirm -> if (page.document.claim(message.request.requestId)) {
                if (page != top || surface != null || fileRequest != null || loginVisible) target.send(NativeMessage.confirm(message.request.requestId, ConfirmResult.DISMISS))
                else showSurface(WebSurface.Confirm(target, message.request))
            }
            is WebMessage.Select -> if (page.document.claim(message.request.requestId)) {
                if (page != top || surface != null || fileRequest != null || loginVisible) target.send(NativeMessage.select(message.request.requestId))
                else showSurface(WebSurface.Select(target, message.request))
            }
            is WebMessage.Share -> if (page == top && policy.isTrustedDocument(message.url)) share(message.url, message.title)
        }
    }

    private fun canOpenProfile(target: ReplyTarget) = active && !disposed && target.alive() &&
        top === target.page && surface == null && !loginVisible && fileRequest == null && !initialSubviewClosed

    fun profileChanged(change: ProfileChange) {
        val message = when (change) {
            is ProfileChange.CompetitionSaved -> NativeMessage.competitionSaved(change.id)
            ProfileChange.Updated -> NativeMessage.profileUpdated
            is ProfileChange.BlockChanged -> NativeMessage.userBlockChanged(change.userId, change.blocked)
        }
        entries.forEach { it.page.send(it.page.document.generation, message) }
    }

    private fun sendAuth(target: ReplyTarget, access: String?) {
        lastTokens[target.key] = access
        target.send(if (access.isNullOrBlank()) NativeMessage.logout else NativeMessage.login(access))
    }

    fun startLogin() {
        // 안내 창의 [로그인]이면 login_prompt(+그 이유), 기록 요청이면 record, 웹이 바로 연 모달이면 web_modal(iOS).
        val prompt = surface as? WebSurface.Login
        if (!loginVisible) loginEntry = when {
            prompt == null -> WebLoginEntry()
            prompt.record -> WebLoginEntry("record", "record")
            else -> WebLoginEntry("login_prompt", prompt.analyticsReason?.takeIf { it in LOGIN_REASONS })
        }
        // A native guest prompt has no pending web login request. Sync auth only on success.
        nativeLoginTarget = (surface as? WebSurface.Login)?.target?.takeIf { it.key !in loginTargets }
        surfaceTimeout?.cancel()
        surface = null
        if (loginVisible) return
        loginVisible = true
    }

    /** The native login screen's skip/back uses this too; durable token determines the result. */
    fun completeLogin(success: Boolean) {
        if (!loginVisible) return
        loginVisible = false
        val record = pendingRecord
        pendingRecord = null
        val nativeTarget = nativeLoginTarget
        nativeLoginTarget = null
        val targets = loginTargets.values.toList()
        loginTargets.clear()
        scope.launch {
            val epoch = model.revision()
            val access = model.token()
            if (disposed || model.revision() != epoch) return@launch
            // If a pre-existing account changed outside this flow, its views are reset by revision observation.
            token = access
            if (success && !access.isNullOrBlank() && nativeTarget?.alive() == true && targets.none { it.key == nativeTarget.key }) {
                sendAuth(nativeTarget, access)
            }
            if (success && !access.isNullOrBlank() && record != null && canOpenProfile(record.first)) openCompetition(record.second)
            targets.filter { it.alive() }.forEach {
                if (!success || access.isNullOrBlank()) it.send(NativeMessage.cancelled) else sendAuth(it, access)
            }
        }
    }

    private fun showSurface(value: WebSurface) {
        surface = value
        // 로그인 안내가 뜬 순간(iOS login_prompt_view). from은 안내가 뜬 웹 화면 이름.
        if (value is WebSurface.Login && !value.record && model.analyticsEnabled.value) {
            model.recordLoginPrompt(value.analyticsReason?.takeIf { it in LOGIN_REASONS }, top?.let { screens[it] }?.parameters?.get("screen_name"))
        }
        surfaceTimeout?.cancel()
        surfaceTimeout = scope.launch { delay(295_000); if (surface === value) dismissSurface() }
    }

    fun confirm(result: ConfirmResult) {
        val shown = surface as? WebSurface.Confirm ?: return
        surface = null
        surfaceTimeout?.cancel()
        shown.target.send(NativeMessage.confirm(shown.request.requestId, result))
    }

    fun select(value: String?, text: String?) {
        val shown = surface as? WebSurface.Select ?: return
        if (value != null && shown.request.options.none { it.value == value }) return
        surface = null
        surfaceTimeout?.cancel()
        val custom = text?.takeIf { it.isNotEmpty() }?.takeIf { shown.request.options.any { it.value == value && it.allowsCustomText } }
        shown.target.send(NativeMessage.select(shown.request.requestId, value, custom))
    }

    fun dismissSurface() {
        when (surface) {
            is WebSurface.Confirm -> confirm(ConfirmResult.DISMISS)
            is WebSurface.Select -> select(null, null)
            is WebSurface.Login -> {
                pendingRecord = null
                surface = null
                surfaceTimeout?.cancel()
                loginTargets.values.forEach { it.send(NativeMessage.cancelled) }
                loginTargets.clear()
            }
            null -> Unit
        }
    }

    private fun file(page: WebViewPage, generation: Long, callback: ValueCallback<Array<Uri>>, params: WebChromeClient.FileChooserParams) {
        if (!active || page != top || surface != null || loginVisible || fileRequest != null) { callback.onReceiveValue(null); return }
        val imageOnly = params.acceptTypes.filter { it.isNotBlank() }.all { it.startsWith("image/") }
        if (!imageOnly || params.isCaptureEnabled || params.mode !in setOf(WebChromeClient.FileChooserParams.MODE_OPEN, WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE)) {
            callback.onReceiveValue(null); return
        }
        val request = FileRequest(ReplyTarget(page, generation), callback, params.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE)
        fileRequest = request
        chooseFile(request)
    }

    fun finishFile(uris: Array<Uri>?, expected: FileRequest? = fileRequest) {
        val request = fileRequest ?: return
        if (request !== expected) return
        fileRequest = null
        request.callback.onReceiveValue(uris?.takeIf { request.target.alive() })
    }

    fun consumeBack(page: WebViewPage?): Boolean {
        if (page == null || page !== backDestination) return false
        backDestination = null
        return true
    }

    fun clearAnalytics() {
        pendingLoads.clear()
        screens.clear()
    }

    private fun loadResult(page: WebViewPage, duration: Long, result: String) {
        if (!model.analyticsEnabled.value) return
        val screen = screens[page]?.parameters?.get("screen_name")
        if (result == "ok" && screen == null) pendingLoads[page] = duration
        else model.recordLoad(screen, duration, result)
    }

    private fun documentEnded(page: WebViewPage) {
        pendingLoads.remove(page)
        screens.remove(page)
        if (surface?.target?.page == page) { surface = null; surfaceTimeout?.cancel() }
        if (fileRequest?.target?.page == page) finishFile(null)
        if (nativeLoginTarget?.page === page) nativeLoginTarget = null
        loginTargets.entries.removeAll { it.value.page == page }
        lastTokens.keys.removeAll { it.startsWith("${page.document.id}:") }
        refreshing.removeAll { it.startsWith("${page.document.id}:") }
    }

    private fun resetPages() {
        surface = null
        surfaceTimeout?.cancel()
        loginVisible = false
        loginTargets.clear()
        nativeLoginTarget = null
        openingProfile?.cancel()
        val old = entries.toList()
        entries.clear()
        rootPath = rootUrl.removePrefix(policy.origin)
        old.forEach { it.page.destroy() }
        token = null
        preparedRevision = null
    }

    fun destroy() {
        disposed = true
        preparation?.cancel()
        resetPages()
        finishFile(null)
    }
}
