package kr.bjj_oss.web

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kr.bjj_oss.data.repository.ErrorShownType
import kr.bjj_oss.data.repository.ProfileChanges
import kr.bjj_oss.data.repository.recordErrorShown
import kr.bjj_oss.data.repository.SessionRepository
import kr.bjj_oss.data.repository.WebSessionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kr.bjj_oss.data.repository.NoticeRepository
import javax.inject.Inject

@HiltViewModel
class WebViewModel @Inject constructor(
    private val sessions: SessionRepository,
    private val webSessions: WebSessionRepository,
    profileChanges: ProfileChanges,
    private val noticeRepository: NoticeRepository,
    private val analytics: kr.bjj_oss.data.repository.AnalyticsRepository,
) : ViewModel() {
    val profileEvents = profileChanges.events
    suspend fun isLoggedIn() = sessions.isLoggedIn()

    val origin get() = webSessions.origin
    val debuggingEnabled get() = webSessions.debuggingEnabled
    val tokenRotations get() = webSessions.tokenRotations
    val revisions get() = sessions.revision
    val loggedIn = sessions.accessToken.map { !it.isNullOrBlank() }
    val hasUnread get() = noticeRepository.hasUnread

    init {
        viewModelScope.launch {
            // 로그인/로그아웃과 수신 신호를 합쳐 최종 서버 상태를 읽는다. 오래된 조회는 취소한다.
            combine(sessions.revision, noticeRepository.unreadInvalidations) { revision, event -> revision to event }
                .collectLatest { noticeRepository.getNoticeUnreadCnt() }
        }
    }

    suspend fun revision() = sessions.revision.first()
    suspend fun token() = sessions.accessToken.first()
    suspend fun validToken() = webSessions.validToken()
    suspend fun prepare() = webSessions.prepare()
    suspend fun refresh(token: String?) = sessions.refreshAccessToken(token)
    suspend fun logout() = sessions.clearSession()

    fun competitionAlertsEnabled() = noticeRepository.invalidateSetting()
    val analyticsEnabled get() = analytics.enabled
    fun recordWebEvent(name: String, params: Map<String, String>, integers: Map<String, Long>) = analytics.recordWeb(name, params, integers)

    // 오류 화면을 이미 기록한 문서 세대(문서 id → 세대). WebView를 붙잡지 않게 id와 세대만 둔다.
    private val reportedFailures = mutableMapOf<String, Long>()

    /** 웹 오류 화면이 보일 때 그 실패를 남긴다(iOS WebAnalytics.loadFailed). 같은 문서 세대의 실패는 한 번만 — 새 로드부터 다시. */
    fun recordWebLoadFailed(documentId: String, generation: Long, code: String?) {
        if (reportedFailures.put(documentId, generation) == generation) return
        analytics.recordErrorShown(ErrorShownType.WEBVIEW_LOAD, code)
    }

    /** 로그인 안내가 뜸(`login_prompt_view`). 이유 · 화면을 모르면 싣지 않는다. */
    fun recordLoginPrompt(reason: String?, from: String?) = analytics.record("login_prompt_view", buildMap {
        reason?.let { put("reason", it) }
        from?.let { put("from", it) }
    })

    /** 이름 붙은 이벤트가 없는 앱 버튼(사전 `element`, `화면.요소`). */
    fun recordUiClick(element: String) = analytics.record("ui_click", mapOf("element" to element))

    fun recordLoad(screen: String?, duration: Long, result: String) {
        val bucket = when {
            duration < 1000 -> "0-1s"
            duration < 2000 -> "1-2s"
            duration < 3000 -> "2-3s"
            duration < 5000 -> "3-5s"
            else -> "5s+"
        }
        analytics.record("screen_load", buildMap {
            put("load_bucket", bucket)
            put("load_ms", duration.toString())
            put("result", result)
            screen?.let { put("screen_name", it) }
        })
    }

    fun unreadNoticeCnt() {
        // Route의 복귀/스택 이벤트도 위 collectLatest 경로에 합쳐 동시 GET의 응답 역전을 줄인다.
        noticeRepository.invalidateUnread()
    }
}
