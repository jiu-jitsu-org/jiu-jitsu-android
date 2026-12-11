package kr.bjj_oss.push

import android.content.Intent
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kr.bjj_oss.BuildConfig
import kr.bjj_oss.ui.components.DockTab
import java.util.UUID
import javax.inject.Inject

/** 화면 준비 전 마지막 클릭 하나를 보류한다. SavedStateHandle로 회전/프로세스 복원에도 유지한다. */
@HiltViewModel
class PushNavigationViewModel @Inject constructor(private val state: SavedStateHandle) : ViewModel() {
    val pending = state.getStateFlow<String?>("push_pending", null)
    private val parser = PushActionParser(BuildConfig.OSS_WEB_ORIGIN, BuildConfig.DEBUG)
    private val links = AppLinkParser(BuildConfig.OSS_WEB_ORIGIN, BuildConfig.DEBUG)

    /** 푸시 알림을 눌러 들어온 Intent면 그 탭(이동할 곳이 없어도), 아니면 null. */
    fun accept(intent: Intent): PushTap? {
        val extras = intent.extras
        val tapped = extras != null && (extras.containsKey("type") || extras.containsKey("pushType"))
        // FCM 자동 표시 알림과 앱 직접 표시 알림 모두 같은 문자열 extras 계약을 사용한다.
        val path = parser.path(extras?.getString("type"), extras?.getString("data"))
        val pushType = extras?.getString("pushType")
        intent.removeExtra("type")
        intent.removeExtra("data")
        intent.removeExtra("pushType")
        if (path != null) state["push_pending"] = "${UUID.randomUUID()}|$path"
        return if (tapped) PushTap(path, noticeType(pushType)) else null
    }

    /**
     * 공유 링크 · 앱 주소로 들어온 Intent면 그 상세를 푸시와 같은 자리에 보류한다(스플래시 · 로그인 뒤 같은 흐름으로 연다).
     * 최근 앱 목록에서 다시 연 작업은 처음 Intent를 다시 싣고 오므로 이미 연 상세를 또 열지 않게 건너뛴다.
     */
    internal fun acceptLink(intent: Intent): AppLink? {
        if (intent.action != Intent.ACTION_VIEW) return null
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
        val link = links.parse(intent.dataString) ?: return null
        state["push_pending"] = "${UUID.randomUUID()}|${link.path}"
        return link
    }

    fun consume(request: String) {
        // 늦게 완료된 이전 클릭이 그 사이 들어온 최신 클릭까지 지우지 않게 비교 후 소비한다.
        if (pending.value == request) state["push_pending"] = null
    }
}

/** 보류한 클릭(`요청ID|경로`, 위 accept · acceptLink가 만듦)을 열 탭. 대회 상세는 대회 탭, 그 밖은 홈 탭(iOS AppTabFeature). */
internal fun pendingTab(request: String): DockTab =
    if (request.substringAfter('|', "").startsWith("/competition/")) DockTab.Competition else DockTab.Home

/** 눌린 푸시. [path]는 앱이 열 화면(모르는 type · 빈 data면 null), [noticeType]은 알림 종류(사전 `notice_type`). */
data class PushTap(val path: String?, val noticeType: String?)

/** 서버 FcmPushType(`NEW_COMMENTS` 등) → 사전 `notice_type`(소문자). 사전에 없는 값은 null(iOS NoticeType). */
internal fun noticeType(pushType: String?): String? =
    pushType?.lowercase(java.util.Locale.ROOT)?.takeIf { it in NOTICE_TYPES }

private val NOTICE_TYPES = setOf(
    "new_comments", "new_child_comments", "contents_like", "comments_like",
    "competition_early_bird_deadline", "competition_registration_deadline", "balance_result",
)
