package kr.bjj_oss.ui.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kr.bjj_oss.data.repository.AnalyticsRepository
import kr.bjj_oss.data.repository.SessionRepository

/** 앱이 직접 그리는 화면(AppNavHost 목적지 · 도크 버튼)의 분석 기록. 주입받은 저장소로만 남긴다. */
@HiltViewModel
class NavigationAnalyticsViewModel @Inject constructor(
    private val analytics: AnalyticsRepository,
    sessions: SessionRepository,
) : ViewModel() {
    /** 게스트인가(세션이 바뀔 때마다 다시 읽음). 아직 모르면 null — 게스트 MY 탭의 로그인 안내를 가른다. */
    val guest: StateFlow<Boolean?> = sessions.revision
        .map { !sessions.isLoggedIn() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun recordScreen(parameters: Map<String, String>) = analytics.record("screen_view", parameters)

    /** 게스트 MY 탭의 로그인 안내(iOS logMyTabLoginPrompt). */
    fun recordMyTabLoginPrompt() = analytics.record("login_prompt_view", mapOf("reason" to "my_tab", "from" to "my_profile"))

    /** 다른 회원 프로필이 처음 보임. [from]은 목적지 인자(연 화면의 사전 값)이고 모르면 싣지 않는다. */
    fun recordProfileView(from: String?) = analytics.record("profile_view", from?.let { mapOf("from" to it) } ?: emptyMap())

    fun recordCompetitionRecordStart(parameters: Map<String, String>) = analytics.record("competition_record_start", parameters)

    /** 이름 없는 앱 버튼 누름(`ui_click`, iOS element 사전 값). */
    fun recordUiClick(element: String) = analytics.record("ui_click", mapOf("element" to element))
}

/** 프로필을 연 웹 화면 → `profile_view` from 사전 값(iOS profileViewEntry). 사전 밖 화면이면 null. */
internal fun profileViewEntry(fromScreen: String?): String? = when (fromScreen) {
    "home_feed", "post_detail", "balance_detail", "competition_list", "competition_calendar",
    "competition_detail", "my_activity" -> fromScreen
    "community_search" -> "search"
    "notification_inbox" -> "notification"
    "blocked_users" -> "blocked_list"
    else -> null
}
