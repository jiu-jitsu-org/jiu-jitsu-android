package kr.bjj_oss.webview

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

enum class ContentCreatedKind { POST, COMMENT, VOTE }

sealed interface WebMessage {
    data object PageReady : WebMessage
    data object Ready : WebMessage
    data class Login(val prompt: Boolean, val reason: String?) : WebMessage
    data object CompetitionAlertsEnabled : WebMessage
    data class Alerts(val content: Boolean, val requestId: String) : WebMessage
    data class ContentCreated(val kind: ContentCreatedKind) : WebMessage
    data class Photos(val requestId: String, val limit: Int) : WebMessage
    data class HomeFeed(val path: String) : WebMessage
    data class TopGlass(val active: Boolean) : WebMessage
    data class HeaderTint(val home: Boolean, val color: Int?) : WebMessage
    data class Analytics(val name: String, val parameters: Map<String, String>, val integers: Map<String, Long> = emptyMap()) : WebMessage
    data object Logout : WebMessage
    data object Refresh : WebMessage
    data class Open(val url: String, val title: String?, val presentation: String) : WebMessage
    data object Close : WebMessage
    data class BackGuard(val enabled: Boolean) : WebMessage
    /** iOS와 동일한 웹 시트 계약. ACK/인증 메시지 종류는 추가하지 않는다. */
    data class SheetOpen(val open: Boolean, val dimmed: Boolean = open) : WebMessage
    data class Confirm(val request: ConfirmRequest) : WebMessage
    data class Select(val request: SelectRequest) : WebMessage
    data class OpenCompetitionRecord(val name: String, val year: Int, val competitionId: Int?) : WebMessage
    data class OpenUserProfile(val userId: Int, val isMe: Boolean) : WebMessage
    data class Share(val url: String, val title: String?) : WebMessage
}

@Serializable
data class ConfirmRequest(
    val requestId: String, val title: String, val confirmText: String,
    val message: String? = null, val cancelText: String? = null,
    val titleParts: DialogTitleParts? = null,
    val destructive: Boolean = false, val dismissOnOutsideTap: Boolean = true,
)
@Serializable
data class DialogTitleParts(val truncatable: String, val suffix: String)
@Serializable
data class SelectRequest(
    val requestId: String, val title: String, val options: List<SelectOption>,
    val customTextMaxLength: Int = 200,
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
        fun alerts(content: Boolean, id: String, enabled: Boolean) = NativeMessage(
            if (content) "CONTENT_ALERTS_RESULT" else "COMPETITION_ALERTS_RESULT",
            buildJsonObject { put("requestId", id); put("deviceEnabled", enabled) })
        fun photos(id: String, files: List<String>) = NativeMessage("PHOTOS_PICKED", buildJsonObject {
            put("requestId", id)
            put("files", buildJsonArray {
                files.forEachIndexed { index, data -> add(buildJsonObject {
                    put("name", "photo-${index + 1}.jpg"); put("mimeType", "image/jpeg"); put("data", data)
                }) }
            })
        })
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
        val envelope = json.parseToJsonElement(raw)
        val obj = if (envelope is JsonPrimitive && envelope.isString) json.parseToJsonElement(envelope.content).jsonObject else envelope.jsonObject
        val type = obj.requiredString("type")
        val p = (obj["payload"] as? JsonObject) ?: JsonObject(emptyMap())
        // 디코더는 순수 계약 처리다. 토큰/개인정보가 들어올 수 있는 payload를 로그로 남기지 않는다.
        when (type) {
            "COMPETITION_ALERTS_ENABLED" -> p.optionalString("requestId")?.takeIf { it.isNotEmpty() }
                ?.let { WebMessage.Alerts(false, it) } ?: WebMessage.CompetitionAlertsEnabled
            "CONTENT_ALERTS_ENABLED" -> WebMessage.Alerts(true, p.requiredString("requestId"))
            "CONTENT_CREATED" -> WebMessage.ContentCreated(ContentCreatedKind.valueOf(p.requiredString("kind")))
            "PICK_PHOTOS" -> WebMessage.Photos(p.requiredString("requestId"), p.requiredInt("limit"))
            "OPEN_HOME_FEED" -> {
                val competition = (p["competitionId"] as? JsonPrimitive)?.intOrNull?.takeIf { it > 0 }
                val category = (p["categoryId"] as? JsonPrimitive)?.intOrNull?.takeIf { it > 0 }
                WebMessage.HomeFeed(when {
                    competition != null -> "/?competitionId=$competition"
                    category != null -> "/?categoryId=$category"
                    else -> "/"
                })
            }
            "SET_TOP_GLASS" -> WebMessage.TopGlass(p.bool("active") == true)
            "HOME_HEADER_TINT", "COMPETITION_HEADER_TINT" -> WebMessage.HeaderTint(type == "HOME_HEADER_TINT", p.optionalString("color")
                ?.takeIf { it.matches(Regex("#[0-9a-fA-F]{6}")) }?.drop(1)?.toInt(16)?.or(0xff000000.toInt()))
            "ANALYTICS_EVENT" -> decodeAnalytics(p)
            "PAGE_READY" -> WebMessage.PageReady
            "WEBVIEW_READY" -> WebMessage.Ready
            "AUTH_LOGIN_PROMPT", "AUTH_LOGIN_MODAL" -> WebMessage.Login(type == "AUTH_LOGIN_PROMPT", p.optionalString("reason"))
            "AUTH_LOGOUT_REQUEST" -> WebMessage.Logout
            "AUTH_TOKEN_REFRESH_REQUEST" -> WebMessage.Refresh
            "CLOSE_SUBVIEW" -> WebMessage.Close
            // 문자열 "true", 숫자, 누락은 false. JSON Boolean만 열린 시트로 인정한다.
            "SET_SHEET_OPEN" -> (p.bool("open") == true).let { WebMessage.SheetOpen(it, it && p.bool("dimmed") != false) }
            "BACK_GUARD", "SET_LEAVE_GUARD" -> WebMessage.BackGuard(p.requiredBoolean("enabled"))
            "OPEN_SUBVIEW" -> WebMessage.Open(p.requiredString("url"), p.optionalString("title"),
                if (p.optionalString("presentation") == "modal") "modal" else "push")
            "SHOW_SHARE_SHEET" -> WebMessage.Share(p.requiredString("url"), p.optionalString("title"))
            "SHOW_CONFIRM_DIALOG" -> WebMessage.Confirm(ConfirmRequest(
                requestId = p.requiredString("requestId"), title = p.requiredString("title"),
                confirmText = p.requiredString("confirmText"), message = p.optionalString("message"),
                cancelText = p.optionalString("cancelText"), destructive = p.bool("destructive") ?: false,
                dismissOnOutsideTap = p.bool("dismissOnOutsideTap") ?: true,
                titleParts = (p["titleParts"] as? JsonObject)?.let { parts ->
                    val prefix = parts.optionalString("truncatable") ?: return@let null
                    DialogTitleParts(prefix, parts.optionalString("suffix") ?: return@let null)
                },
            ))
            "SHOW_SELECT_SHEET" -> WebMessage.Select(SelectRequest(
                requestId = p.requiredString("requestId"), title = p.requiredString("title"),
                submitText = p.requiredString("submitText"), message = p.optionalString("message"),
                customTextPlaceholder = p.optionalString("customTextPlaceholder"),
                customTextMaxLength = (p["customTextMaxLength"] as? JsonPrimitive)
                    ?.takeUnless { it.isString }?.intOrNull?.takeIf { it > 0 } ?: 200,
                options = (p["options"] as? JsonArray).orEmpty().mapNotNull { item ->
                    val option = item as? JsonObject ?: return@mapNotNull null
                    SelectOption(option.optionalString("value") ?: return@mapNotNull null,
                        option.optionalString("label") ?: return@mapNotNull null, option.bool("allowsCustomText") ?: false)
                },
            ))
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
    }.getOrNull()

    private val webParameters = mapOf(
        "balance_vote" to setOf("game_id", "choice", "action", "from"),
        "banner_click" to setOf("banner", "category", "competition_id", "action"),
        "banner_view" to setOf("banner", "category", "competition_id"),
        "belt_prompt" to setOf("action", "from"),
        "belt_update" to setOf("change", "belt", "stripes", "from"),
        "category_select" to setOf("category", "from"),
        "comment_create" to setOf("content_type", "content_id", "is_reply", "is_own_post", "has_mention", "from"),
        "comment_delete" to setOf("action", "is_reply"),
        "comment_sort_change" to setOf("sort"),
        "competition_filter_apply" to setOf("filter", "state", "region"),
        "competition_info_report" to setOf("competition_id", "reason"),
        "competition_interest" to setOf("state", "competition_id", "from", "reg_status"),
        "competition_link_click" to setOf("competition_id", "link_type", "reg_status", "from"),
        "competition_story_more" to setOf("competition_id", "story_count"),
        "competition_view_change" to setOf("view", "action"),
        "content_alert_toggle" to setOf("content_type", "state", "from", "competition_id"),
        "content_hide" to setOf("content_id", "action", "from"),
        "content_like" to setOf("content_type", "content_id", "state", "from"),
        "content_save" to setOf("content_id", "state", "from"),
        "error_shown" to setOf("error_type", "error_code", "field", "content_type"),
        "feature_interest" to setOf("feature", "from"),
        "feed_competition_filter" to setOf("competition_id", "action", "from"),
        "link_open" to setOf("content_type", "link_host"),
        "list_load_more" to setOf("page"),
        "login_prompt_view" to setOf("reason", "from"),
        "notification_read_all" to emptySet(),
        "open_app_click" to setOf("content_type", "from", "result"),
        "photo_attach" to setOf("method", "photo_count", "result"),
        "post_create" to setOf("from", "category", "has_photo", "photo_count", "tag_count", "has_competition", "competition_id", "competition_pick", "body_len"),
        "post_delete" to setOf("content_id", "from", "has_comments"),
        "post_edit" to setOf("content_id", "category", "from"),
        "post_write_cancel" to setOf("from", "has_input"),
        "post_write_start" to setOf("from", "category", "competition_id"),
        "report_submit" to setOf("content_type", "reason", "from"),
        "screen_view" to setOf("screen_name", "screen_class", "from", "section"),
        "search" to setOf("result_bucket", "from"),
        "select_content" to setOf("content_type", "content_id", "from", "competition_id", "notice_type", "position", "was_unread"),
        "share" to setOf("content_type", "content_id", "method"),
        "ui_click" to setOf("element"),
        "user_block" to setOf("state", "from"),
        "web_vital" to setOf("metric", "rating", "metric_value"),
    )
    private fun decodeAnalytics(payload: JsonObject): WebMessage.Analytics? {
        val name = payload.requiredString("name")
        val allowed = webParameters[name] ?: return null
        val strings = mutableMapOf<String, String>()
        val integers = mutableMapOf<String, Long>()
        val params = payload["params"]
        if (params != null && params !is JsonObject) return null
        val values = (params as? JsonObject).orEmpty()
        if (values.size > 24) return null
        for ((key, raw) in values) {
            if (key !in allowed || !parameterName.matches(key) || key in reservedKeys || reservedPrefixes.any(key::startsWith)) return null
            val value = raw as? JsonPrimitive ?: return null
            if (value.isString) {
                if (value.content.codePointCount(0, value.content.length) > 100) return null
                strings[key] = value.content
            }
            else {
                val number = value.content.toBigDecimalOrNull() ?: return null
                if (number.abs() > MAX_SAFE_INTEGER || number.stripTrailingZeros().scale() > 0) return null
                integers[key] = number.toLong()
            }
        }
        return WebMessage.Analytics(name, strings, integers)
    }

    private val parameterName = Regex("[A-Za-z][A-Za-z0-9_]{0,39}")
    private val reservedKeys = setOf("surface", "search_term", "user_id", "analytics_id")
    private val reservedPrefixes = listOf("google_", "firebase_", "ga_")
    private val MAX_SAFE_INTEGER = 9007199254740991L.toBigDecimal()

    private fun JsonObject.bool(key: String) =
        (get(key) as? JsonPrimitive)?.takeUnless { it.isString }?.booleanOrNull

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
    private fun JsonObject.optionalString(key: String): String? =
        (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content
}
