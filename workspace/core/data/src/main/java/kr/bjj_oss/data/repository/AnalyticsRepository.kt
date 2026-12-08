package kr.bjj_oss.data.repository

import kotlinx.coroutines.flow.StateFlow

interface AnalyticsRepository {
    val enabled: StateFlow<Boolean>
    fun setAccount(analyticsId: String?, accountType: String?, method: String?)
    fun setUserProperty(name: String, value: String?)
    fun updateAccount(analyticsId: String?, accountType: String?)
    fun resetAccountData()
    fun setEnabled(value: Boolean)
    fun recordWeb(name: String, strings: Map<String, String>, integers: Map<String, Long>)
    fun record(name: String, parameters: Map<String, String>, surface: String = "native")
}
