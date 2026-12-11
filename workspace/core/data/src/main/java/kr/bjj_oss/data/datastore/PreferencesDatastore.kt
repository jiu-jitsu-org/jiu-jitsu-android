package kr.bjj_oss.data.datastore

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kr.bjj_oss.data.utils.decryptPreferenceOrNull
import kr.bjj_oss.data.utils.encryptToBlob
import dagger.hilt.android.qualifiers.ApplicationContext
import jakarta.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.Base64

private val Context.appPrefs by preferencesDataStore(name = "jiu_jitsu_app_prefs")

object PrefKeys {
    val GUEST_BROWSE = booleanPreferencesKey("jjp_guest_browse")
    val LAST_LOGIN_PROVIDER = stringPreferencesKey("jjp_last_login_provider")
    val PROVIDER = stringPreferencesKey("jjp_login_provider")
    val USER_ID = stringPreferencesKey("jjp_user_id")
    val USER_TOKEN: Preferences.Key<String> = stringPreferencesKey("jjp_user_token")
    val USER_REFRESH_TOKEN: Preferences.Key<String> = stringPreferencesKey("jjp_user_refresh_token")
    val USER_NICK_NAME: Preferences.Key<String> = stringPreferencesKey("jjp_user_nick_name")
    val USER_PROFILE_IMG: Preferences.Key<String> = stringPreferencesKey("jjp_user_profile_img")
}

class SecurePreferences @Inject constructor (
    @ApplicationContext private val context: Context
) {

    suspend fun rememberGuestBrowse() {
        context.appPrefs.edit { prefs ->
            if (prefs[PrefKeys.USER_TOKEN] == null) prefs[PrefKeys.GUEST_BROWSE] = true
        }
    }

    suspend fun isGuestBrowseRemembered(): Boolean =
        context.appPrefs.data.first()[PrefKeys.GUEST_BROWSE] == true

    suspend fun clear(keepProvider: Boolean, keepRecentProvider: Boolean = true) {
        context.appPrefs.edit { prefs ->
            val provider = prefs[PrefKeys.PROVIDER]
            val lastProvider = prefs[PrefKeys.LAST_LOGIN_PROVIDER] ?: provider
            prefs.clear()
            if (keepRecentProvider && lastProvider != null) prefs[PrefKeys.LAST_LOGIN_PROVIDER] = lastProvider
            if (keepProvider && provider != null) prefs[PrefKeys.PROVIDER] = provider
        }
    }

    /**
     * Persists one encrypted value.
     *
     * Prefer [setEncryptedValues] when several values form one logical state, such as an access
     * and refresh token pair. A single DataStore edit prevents readers from observing half of an
     * updated session.
     */
    suspend fun setValueToEncrypt(
        key: Preferences.Key<String>,
        plainStr: String?,
    ) {
        context.appPrefs.edit { prefs ->
            if (plainStr == null) prefs.remove(key)
            else {
                val blob = encryptToBlob(plainStr.encodeToByteArray())
                prefs[key] = Base64.getEncoder().encodeToString(blob)
            }
        }
    }

    /** Atomically writes or removes a group of encrypted string preferences. */
    suspend fun setEncryptedValues(values: Map<Preferences.Key<String>, String?>) {
        context.appPrefs.edit { prefs ->
            if (values[PrefKeys.USER_TOKEN] != null) prefs.remove(PrefKeys.GUEST_BROWSE)
            values.forEach { (key, plainValue) ->
                if (plainValue == null) {
                    prefs.remove(key)
                } else {
                    val blob = encryptToBlob(plainValue.encodeToByteArray())
                    prefs[key] = Base64.getEncoder().encodeToString(blob)
                }
            }
        }
    }

    fun getValueToDecrypt(
        key: Preferences.Key<String>,
    ): Flow<String?> = context.appPrefs.data.map { prefs ->
        decryptOrReset(prefs, key)
    }

    // 같은 스냅샷에서 두 토큰을 읽는다. 갱신 토큰만 손상된 경우에도 앞서 읽은
    // 액세스 토큰이 메모리에 남아 로그인 상태로 판정되는 것을 막는다.
    internal suspend fun readTokens(): Pair<String?, String?> {
        val prefs = context.appPrefs.data.first()
        val access = decryptOrReset(prefs, PrefKeys.USER_TOKEN)
        if (access == null && prefs[PrefKeys.USER_TOKEN] != null) return null to null
        val refresh = decryptOrReset(prefs, PrefKeys.USER_REFRESH_TOKEN)
        if (refresh == null && prefs[PrefKeys.USER_REFRESH_TOKEN] != null) return null to null
        return access to refresh
    }

    private suspend fun decryptOrReset(prefs: Preferences, key: Preferences.Key<String>): String? {
        val encoded = prefs[key] ?: return null
        return decryptPreferenceOrNull(encoded) ?: run {
            // 일반 로그아웃과 달리 최근 로그인도 같은 키로 암호화되어 복구할 수 없다.
            // 읽기 이후 새 로그인이나 토큰 갱신이 완료됐다면 새 세션은 보존한다.
            context.appPrefs.edit { current ->
                if (current == prefs) current.clear()
            }
            null
        }
    }
}
