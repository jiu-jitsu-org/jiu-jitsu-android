package kr.bjj_oss.data.repository

import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RecentErrorRepository @Inject constructor() {
    data class Entry(val code: String, val timestamp: Long)

    @Volatile
    var latest: Entry? = null
        private set

    fun record(code: String?) {
        if (code != null) latest = Entry(code, System.currentTimeMillis())
    }
}
