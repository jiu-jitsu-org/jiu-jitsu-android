package kr.bjj_oss.data.repository

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.time.LocalDate
import androidx.datastore.preferences.core.longPreferencesKey
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

// 모든 프로필이 공유하는 힌트이므로 로그아웃 때 비워지는 세션 저장소와 분리한다.
private val Context.profileHints by preferencesDataStore(name = "profile_hints")
private val opened = booleanPreferencesKey("favoriteStyleCardsOpened")

private val lastBeltCheck = longPreferencesKey("lastBeltCheckDay")
private val snoozeUntil = longPreferencesKey("beltPromptSnoozeUntilDay")

class ProfileHintRepository @Inject constructor(@ApplicationContext context: Context) {
    private val preferences = context.profileHints

    suspend fun claimBeltCheck(today: LocalDate = LocalDate.now()): Boolean {
        val day = today.toEpochDay()
        var claimed = false
        try {
            preferences.edit { values ->
                if (values[lastBeltCheck] != day && day >= (values[snoozeUntil] ?: Long.MIN_VALUE)) {
                    values[lastBeltCheck] = day
                    claimed = true
                }
            }
        } catch (_: IOException) { return false }
        return claimed
    }

    suspend fun snoozeBeltPrompt() {
        try {
            preferences.edit { it[snoozeUntil] = LocalDate.now().plusDays(7).toEpochDay() }
        } catch (_: IOException) {
            // The prompt can still be dismissed when device preferences are unavailable.
        }
    }

    val hasOpenedFavorites: Flow<Boolean> = preferences.data.map { it[opened] == true }
        .catch { if (it is IOException) emit(true) else throw it }

    /** 포갠 덱을 직접 펼쳤을 때 기록한다. 빈 앞면에서 편집기로 진입하는 동작은 기록 대상에서 제외한다. */
    suspend fun recordFavoritesOpened() {
        try {
            preferences.edit { it[opened] = true }
        } catch (_: IOException) {
            // 기록에 실패해도 현재 덱은 펼쳐진다. 이후 방문에서는 힌트가 다시 나타날 수 있다.
        }
    }
}
