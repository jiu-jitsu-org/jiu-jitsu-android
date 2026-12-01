package kr.bjj_oss.webview

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

sealed interface WebMessage {
    data object Ready : WebMessage
    data class Login(val prompt: Boolean, val reason: String?) : WebMessage
    data object CompetitionAlertsEnabled : WebMessage
    data class Analytics(val name: String, val parameters: Map<String, String>) : WebMessage
    data object Logout : WebMessage
    data object Refresh : WebMessage
    data class Open(val url: String, val title: String?, val presentation: String) : WebMessage
    data object Close : WebMessage
    data class BackGuard(val enabled: Boolean) : WebMessage
    /** iOS와 동일한 웹 시트 계약. ACK/인증 메시지 종류는 추가하지 않는다. */
    data class SheetOpen(val open: Boolean) : WebMessage
    data class Confirm(val request: ConfirmRequest) : WebMessage
    data class Select(val request: SelectRequest) : WebMessage
    data class OpenCompetitionRecord(val name: String, val year: Int, val competitionId: Int?) : WebMessage
    data class OpenUserProfile(val userId: Int, val isMe: Boolean) : WebMessage
    data class Share(val url: String, val title: String?) : WebMessage
    data class RejectedDialog(val requestId: String, val select: Boolean) : WebMessage
}

@Serializable
data class ConfirmRequest(
    val requestId: String, val title: String, val confirmText: String,
    val message: String? = null, val cancelText: String? = null,
    val destructive: Boolean = false, val dismissOnOutsideTap: Boolean = true,
)
@Serializable
data class SelectRequest(
    val requestId: String, val title: String, val options: List<SelectOption>,
    val submitText: String, val message: String? = null, val customTextPlaceholder: String? = null,
)
@Serializable
data class SelectOption(val value: String, val label: String, val allowsCustomText: Boolean = false)

enum class ConfirmResult(val wire: String) { CONFIRM("confirm"), CANCEL("cancel"), DISMISS("dismiss") }

/** Native-to-web messages are delivered to a specific document generation. */
class NativeMessage private constructor(internal val type: String, private val payload: JsonObject? = null) {
    internal fun json(): String = buildJsonObject {
        put("type", type)
        payload?.let { put("payload", it) }
    }.toString()
    override fun toString(): String = type // Never expose a token via diagnostic interpolation.
    companion object {
        fun login(token: String) = NativeMessage("AUTH_LOGIN_SUCCESS", buildJsonObject { put("accessToken", token) })
        val cancelled get() = NativeMessage("AUTH_LOGIN_CANCELLED")
        val expired get() = NativeMessage("AUTH_SESSION_EXPIRED")
        val logout get() = NativeMessage("AUTH_LOGOUT")
        fun competitionSaved(id: Int) = NativeMessage("COMPETITION_RECORD_SAVED", buildJsonObject { put("competitionId", id.toString()) })
        val profileUpdated get() = NativeMessage("PROFILE_UPDATED")
        fun userBlockChanged(userId: Int, blocked: Boolean) = NativeMessage("USER_BLOCK_CHANGED", buildJsonObject {
            put("userId", userId)
            put("blocked", blocked)
        })
        val back get() = NativeMessage("BACK_PRESSED")
        fun confirm(id: String, result: ConfirmResult) = NativeMessage("CONFIRM_DIALOG_RESULT", buildJsonObject {
            put("requestId", id); put("result", result.wire)
        })
        fun select(id: String, value: String? = null, customText: String? = null) =
            NativeMessage("SELECT_SHEET_RESULT", buildJsonObject {
                put("requestId", id); put("result", if (value == null) "dismiss" else "submit")
                value?.let { put("value", it) }; customText?.let { put("customText", it) }
            })
    }
}

object BridgeCodec {
    private val json = Json { ignoreUnknownKeys = true }
    fun decode(raw: String): WebMessage? = runCatching {
        require(raw.length <= 65536)
        val obj = json.parseToJsonElement(raw).jsonObject
        val type = obj.requiredString("type")
        val p = obj["payload"]?.jsonObject ?: JsonObject(emptyMap())
        // 디코더는 순수 계약 처리다. 토큰/개인정보가 들어올 수 있는 payload를 로그로 남기지 않는다.
        when (type) {
            "COMPETITION_ALERTS_ENABLED" -> WebMessage.CompetitionAlertsEnabled
            "ANALYTICS_EVENT" -> decodeAnalytics(p)
            "WEBVIEW_READY" -> WebMessage.Ready
            "AUTH_LOGIN_PROMPT", "AUTH_LOGIN_MODAL" -> WebMessage.Login(type == "AUTH_LOGIN_PROMPT", p.optionalString("reason"))
            "AUTH_LOGOUT_REQUEST" -> WebMessage.Logout
            "AUTH_TOKEN_REFRESH_REQUEST" -> WebMessage.Refresh
            "CLOSE_SUBVIEW" -> WebMessage.Close
            // 문자열 "true", 숫자, 누락은 false. JSON Boolean만 열린 시트로 인정한다.
            "SET_SHEET_OPEN" -> WebMessage.SheetOpen((p["open"] as? JsonPrimitive)?.let {
                !it.isString && it.booleanOrNull == true
            } == true)
            "BACK_GUARD" -> WebMessage.BackGuard(p.requiredBoolean("enabled"))
            "OPEN_SUBVIEW" -> WebMessage.Open(p.requiredString("url"), p.optionalString("title"),
                (p.optionalString("presentation") ?: "push").also { require(it in setOf("push", "modal")) })
            "SHOW_SHARE_SHEET" -> WebMessage.Share(p.requiredString("url"), p.optionalString("title"))
            "SHOW_CONFIRM_DIALOG" -> WebMessage.Confirm(json.decodeFromJsonElement<ConfirmRequest>(p.also { validateConfirm(it) }).also {
                require(it.requestId.isNotBlank() && it.title.isNotBlank() && it.confirmText.isNotBlank())
            })
            "SHOW_SELECT_SHEET" -> WebMessage.Select(json.decodeFromJsonElement<SelectRequest>(p.also { validateSelect(it) }).also {
                require(it.requestId.isNotBlank() && it.title.isNotBlank() && it.submitText.isNotBlank())
                require(it.options.size in 1..100 && it.options.all { o -> o.value.isNotBlank() && o.label.isNotBlank() })
                require(it.options.map { o -> o.value }.distinct().size == it.options.size)
            })
            "OPEN_COMPETITION_RECORD" -> WebMessage.OpenCompetitionRecord(
                p.requiredString("name").trim().also { require(it.isNotEmpty()) },
                p.requiredInt("year").also { require(it in 1990..(java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) + 1)) },
                (p["competitionId"] as? JsonPrimitive)?.intOrNull?.takeIf { it > 0 },
            )
            "OPEN_USER_PROFILE" -> WebMessage.OpenUserProfile(
                userId = p.requiredInt("userId"),
                isMe = p.requiredBoolean("isMe"),
            )
            else -> null
        }
    }.getOrElse { rejectedDialog(raw) }

    private val webEvents = setOf(
        "screen_view", "login_prompt_view", "select_content", "list_load_more", "post_write_start", "photo_attach",
        "post_write_cancel", "post_create", "post_edit", "post_delete", "comment_create", "comment_delete",
        "comment_sort_change", "link_open", "competition_filter_apply", "competition_view_change", "banner_view",
        "banner_click", "competition_interest", "competition_link_click", "competition_story_more",
        "feed_competition_filter", "competition_info_report", "notification_read_all", "content_alert_toggle",
        "share", "open_app_click", "content_like", "content_save", "content_hide", "report_submit", "user_block",
        "balance_vote", "belt_update", "belt_prompt", "error_shown", "web_vital", "ui_click", "category_select",
        "search", "feature_interest",
    )
    private val analyticsKeys = setOf("from", "result", "action", "state", "section", "screen_name", "content_type",
        "category", "type", "view", "page", "method", "load_ms", "metric_value", "metric_name")
    private fun decodeAnalytics(payload: JsonObject): WebMessage.Analytics? {
        val name = payload.requiredString("name")
        if (name !in webEvents) return null
        val params = payload["params"]?.jsonObject.orEmpty()
        if (params.size > 24) return null
        val values = mutableMapOf<String, String>()
        for ((key, raw) in params) {
            val value = raw as? JsonPrimitive ?: return null
            if (!value.isString && value.longOrNull == null) return null
            if (key in analyticsKeys && value.content.matches(Regex("[a-zA-Z0-9_-]{1,100}"))) values[key] = value.content
        }
        return WebMessage.Analytics(name, values)
    }

    private fun rejectedDialog(raw: String): WebMessage? = runCatching {
        if (raw.length > 65536) return null
        val obj = json.parseToJsonElement(raw).jsonObject
        val type = obj.requiredString("type")
        if (type !in setOf("SHOW_CONFIRM_DIALOG", "SHOW_SELECT_SHEET")) return null
        WebMessage.RejectedDialog(obj.getValue("payload").jsonObject.requiredString("requestId"), type == "SHOW_SELECT_SHEET")
    }.getOrNull()

    private fun validateConfirm(p: JsonObject) {
        listOf("requestId", "title", "confirmText").forEach { p.requiredString(it) }
        listOf("message", "cancelText").forEach { p.optionalString(it) }
        listOf("destructive", "dismissOnOutsideTap").forEach { p.optionalBoolean(it) }
    }
    private fun validateSelect(p: JsonObject) {
        listOf("requestId", "title", "submitText").forEach { p.requiredString(it) }
        listOf("message", "customTextPlaceholder").forEach { p.optionalString(it) }
        p.getValue("options").jsonArray.forEach {
            val option = it.jsonObject
            option.requiredString("value"); option.requiredString("label"); option.optionalBoolean("allowsCustomText")
        }
    }
    private fun JsonObject.optionalBoolean(key: String) {
        get(key)?.let { require(it is JsonPrimitive && !it.isString && it.booleanOrNull != null) }
    }

    fun script(origin: String, documentKey: String, message: NativeMessage): String =
        """(() => {
          if (window.location.origin !== ${literal(origin)}) return false;
          if (window.__ossNativeDocument !== ${literal(documentKey)}) return false;
          if (typeof window.WebBridge?.receive !== "function") return false;
          window.WebBridge.receive(${literal(message.json())});
          return true;
        })();""".trimIndent()

    internal fun literal(value: String) = JsonPrimitive(value).toString()
        .replace("\u2028", "\\u2028").replace("\u2029", "\\u2029")
    private fun JsonObject.requiredString(key: String): String = getValue(key).jsonPrimitive.let {
        require(it.isString && it.content.isNotBlank()); it.content
    }
    private fun JsonObject.requiredInt(key: String): Int = getValue(key).jsonPrimitive.let {
        require(!it.isString)
        requireNotNull(it.intOrNull)
    }
    private fun JsonObject.requiredBoolean(key: String): Boolean = getValue(key).jsonPrimitive.let {
        require(!it.isString)
        requireNotNull(it.booleanOrNull)
    }
    private fun JsonObject.optionalString(key: String): String? = get(key)?.let {
        require(it is JsonPrimitive && it.isString); it.content
    }
}
