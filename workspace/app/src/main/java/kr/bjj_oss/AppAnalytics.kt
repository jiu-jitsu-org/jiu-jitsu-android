package kr.bjj_oss

import android.content.Context
import android.os.Bundle
import com.google.firebase.analytics.FirebaseAnalytics
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kr.bjj_oss.data.repository.AnalyticsRepository
import kr.bjj_oss.model.BELT_RANK_LIST

@Singleton
class AppAnalytics @Inject constructor(@ApplicationContext context: Context) : AnalyticsRepository {
    private val preferences = context.getSharedPreferences("analytics", Context.MODE_PRIVATE)
    private val key = "jj.analytics.collection_enabled"
    private val state = MutableStateFlow(preferences.getBoolean(key, true))
    private val firebase = FirebaseAnalytics.getInstance(context)
    override val enabled = state.asStateFlow()

    init { firebase.setAnalyticsCollectionEnabled(state.value) }

    override fun setAccount(analyticsId: String?, accountType: String?, method: String?) {
        firebase.setUserId(analyticsId?.takeIf { it.isNotBlank() })
        setUserProperty("account_type", accountType?.lowercase()?.takeIf { it in setOf("member", "operator", "internal") })
        setUserProperty("login_method", method?.lowercase()?.takeIf { it in setOf("google", "kakao", "apple") })
    }

    override fun updateAccount(analyticsId: String?, accountType: String?) {
        analyticsId?.takeIf { it.isNotBlank() }?.let(firebase::setUserId)
        val type = accountType?.lowercase()
        if (type in setOf("member", "operator", "internal")) setUserProperty("account_type", type)
    }

    private val properties = mutableMapOf<String, String?>()

    @Synchronized
    override fun setUserProperty(name: String, value: String?) {
        if (properties.containsKey(name) && properties[name] == value) return
        firebase.setUserProperty(name, value)
        properties[name] = value
    }

    @Synchronized
    override fun resetAccountData() {
        firebase.resetAnalyticsData()
        properties.clear()
    }

    @Synchronized
    override fun setEnabled(value: Boolean) {
        firebase.setAnalyticsCollectionEnabled(value)
        state.value = value
        preferences.edit().putBoolean(key, value).apply()
    }

    override fun recordWeb(name: String, strings: Map<String, String>, integers: Map<String, Long>) {
        record(name, strings + integers.mapValues { it.value.toString() }, "webview")
        // 웹의 띠 묻기 시트가 띠를 저장함. 웹은 사용자 속성을 정하지 않으므로 앱이 바로 맞춘다(iOS WebAnalytics).
        if (name == "belt_update" && enabled.value) webBeltProperties(strings["belt"], integers["stripes"])?.let { (belt, stripes) ->
            setUserProperty("belt", belt)
            setUserProperty("stripes", stripes)
        }
    }

    @Synchronized
    override fun record(name: String, parameters: Map<String, String>, surface: String) {
        if (surface !in setOf("native", "webview") || !enabled.value || !isRecordable(name, parameters)) return
        val bundle = Bundle()
        for ((key, value) in parameters) {
            // 숫자 키라도 숫자가 아닌 값이면 기록째 버리지 않고 문자열로 남긴다(iOS는 문자열 값을 그대로 기록).
            val number = if (key == "load_ms" || key == "metric_value") value.toLongOrNull() else null
            if (number != null) bundle.putLong(key, number) else bundle.putString(key, value)
        }
        bundle.putString("surface", surface)
        firebase.logEvent(name, bundle)
    }
}

/** 이벤트 이름 사전(iOS AnalyticsEvent.Name과 같음). 웹 브리지도 이름은 여기서만 거른다(BridgeCodec은 형식만). */
private val eventNames = setOf(
    "app_open", "session_restore", "guest_start", "login_start",
    "login", "login_fail", "sign_up", "logout",
    "account_delete", "push_permission_result", "push_settings_prompt", "app_update_prompt",
    "push_open", "deeplink_open", "profile_view", "profile_edit",
    "competition_record_start", "competition_record_save", "screen_load", "notification_setting_change",
    "support_contact", "screen_view", "login_prompt_view", "select_content",
    "list_load_more", "post_write_start", "photo_attach", "post_write_cancel",
    "post_create", "post_edit", "post_delete", "comment_create",
    "comment_delete", "comment_sort_change", "link_open", "competition_filter_apply",
    "competition_view_change", "banner_view", "banner_click", "competition_interest",
    "competition_link_click", "competition_story_more", "feed_competition_filter", "competition_info_report",
    "notification_read_all", "content_alert_toggle", "share", "open_app_click",
    "content_like", "content_save", "content_hide", "report_submit",
    "user_block", "balance_vote", "belt_update", "belt_prompt",
    "error_shown", "web_vital", "ui_click", "category_select",
    "search", "feature_interest",
)
private val validName = Regex("[A-Za-z][A-Za-z0-9_]{0,39}")
private val reservedPrefixes = listOf("firebase_", "google_", "ga_")
private val reservedKeys = setOf("surface", "search_term", "user_id", "analytics_id")

/**
 * GA가 조용히 버리거나 잘라 내는 기록을 보내기 전에 거른다(iOS AnalyticsValidation): 사전에 있는 이름,
 * 규칙에 맞는 키(예약 키 · 접두어 X), `surface`를 더해 25개 이하, 값 100자 이하. 하나라도 어긋나면 기록 전체를 버린다.
 */
internal fun isRecordable(name: String, parameters: Map<String, String>): Boolean =
    name in eventNames && parameters.size <= 24 && parameters.all { (key, value) ->
        validName.matches(key) && reservedPrefixes.none(key::startsWith) && key !in reservedKeys &&
            value.codePointCount(0, value.length) <= 100
    }

/** 웹이 보낸 belt_update의 띠 · 그랄 → 사용자 속성 값(belt 소문자, stripes 0~4). 사전 밖 값이면 null. */
internal fun webBeltProperties(belt: String?, stripes: Long?): Pair<String, String>? {
    val rank = belt?.uppercase()?.takeIf { value -> BELT_RANK_LIST.any { it.name == value } } ?: return null
    val count = stripes?.takeIf { it in 0L..4L } ?: return null
    return rank.lowercase() to count.toString()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class AnalyticsModule {
    @Binds abstract fun analytics(implementation: AppAnalytics): AnalyticsRepository
}
