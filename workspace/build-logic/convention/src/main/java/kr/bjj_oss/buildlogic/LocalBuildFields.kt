package kr.bjj_oss.buildlogic

import com.android.build.api.dsl.BuildType
import org.gradle.api.Project
import java.util.Properties

class LocalBuildFields(project: Project) {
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
        stringField("WEB_ORIGIN", "OSS_WEB_ORIGIN", shared = false, fallback = "", allowGradleOverride = true)
    }
}
