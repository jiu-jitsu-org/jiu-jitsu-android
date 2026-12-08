package kr.bjj_oss.data.session

import android.util.Base64
import com.squareup.moshi.JsonAdapter

internal fun jwtExpirySeconds(token: String, adapter: JsonAdapter<Map<*, *>>): Long? = runCatching {
    val payload = token.split('.').getOrNull(1) ?: return null
    val json = String(Base64.decode(payload, Base64.URL_SAFE or Base64.NO_WRAP), Charsets.UTF_8)
    (adapter.fromJson(json)?.get("exp") as? Number)?.toLong()
}.getOrNull()
