package kr.bjj_oss.buildlogic

import com.android.build.api.dsl.BuildType
import org.gradle.api.Project
import java.net.URI
import java.util.Properties

class LocalBuildFields(private val project: Project) {
    private val properties = Properties().apply {
        project.rootProject.file("local.properties").inputStream().use { load(it) }
    }
    private val providers = project.providers

    fun BuildType.stringField(
        key: String,
        field: String = key,
        shared: Boolean = true,
        fallback: String? = null,
        allowGradleOverride: Boolean = false,
    ): String {
        fun lookup(name: String): String? =
            (if (allowGradleOverride) providers.gradleProperty(name).orNull else null)
                ?: properties.getProperty(name)

        val selected = if (name == "debug") "DEV_$key" else key
        val raw = lookup(selected) ?: (if (shared && selected != key) lookup(key) else null)
            ?: fallback ?: error("Missing local.properties key: $selected")
        val value = raw.trim().removeSurrounding("\"").let {
            if (key == "WEB_ORIGIN") it.trimEnd('/') else it
        }
        require(value.none { it.isISOControl() }) { "Invalid control character in $selected" }
        val literal = value.replace("\\", "\\\\").replace("\"", "\\\"")
        buildConfigField("String", field, "\"$literal\"")
        return value
    }

    fun BuildType.webOrigin() {
        webOriginValue()
    }

    /**
     * 웹 origin을 BuildConfig에 싣고, App Links로 받을 호스트(소문자)를 돌려준다. 웹 주소가 없거나 호스트를 읽지 못하면
     * 예약 호스트(RFC 2606)라 아무 링크도 받지 않는다 — 빈 host는 모든 호스트와 맞으므로 쓰지 않는다.
     */
    fun BuildType.webOriginWithHost(): String {
        val origin = webOriginValue()
        val host = runCatching { URI(origin).host }.getOrNull()?.lowercase()?.takeIf { it.isNotBlank() }
        if (host == null && origin.isNotBlank()) project.logger.warn("WEB_ORIGIN에서 호스트를 읽지 못해 공유 링크를 받지 않습니다($name)")
        return host ?: "invalid.invalid"
    }

    private fun BuildType.webOriginValue(): String =
        stringField("WEB_ORIGIN", "OSS_WEB_ORIGIN", shared = false, fallback = "", allowGradleOverride = true)
}
