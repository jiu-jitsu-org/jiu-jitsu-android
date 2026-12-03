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

@Singleton
class AppAnalytics @Inject constructor(@ApplicationContext context: Context) : AnalyticsRepository {
    private val preferences = context.getSharedPreferences("analytics", Context.MODE_PRIVATE)
    private val key = "jj.analytics.collection_enabled"
    private val state = MutableStateFlow(preferences.getBoolean(key, true))
    private val firebase = FirebaseAnalytics.getInstance(context)
    override val enabled = state.asStateFlow()

    init { firebase.setAnalyticsCollectionEnabled(state.value) }

    override fun setEnabled(value: Boolean) {
        state.value = value
        firebase.setAnalyticsCollectionEnabled(value)
        preferences.edit().putBoolean(key, value).apply()
    }

    override fun recordWeb(name: String, strings: Map<String, String>, integers: Map<String, Long>) {
        if (!enabled.value) return
        firebase.logEvent(name, Bundle().apply {
            strings.forEach { (key, value) -> putString(key, value) }
            integers.forEach { (key, value) -> putLong(key, value) }
            putString("surface", "webview")
        })
    }

    override fun record(name: String, parameters: Map<String, String>, surface: String) {
        if (!enabled.value) return
        firebase.logEvent(name, Bundle().apply {
            parameters.forEach { (key, value) ->
                if (key in setOf("load_ms", "metric_value") && value.toLongOrNull() != null) putLong(key, value.toLong())
                else putString(key, value)
            }
            putString("surface", surface)
        })
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class AnalyticsModule {
    @Binds abstract fun analytics(implementation: AppAnalytics): AnalyticsRepository
}
