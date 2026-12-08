package kr.bjj_oss.web

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kr.bjj_oss.data.repository.ProfileChanges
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
