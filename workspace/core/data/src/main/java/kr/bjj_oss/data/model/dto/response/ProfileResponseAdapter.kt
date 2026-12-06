package kr.bjj_oss.data.model.dto.response

import com.squareup.moshi.*
import java.lang.reflect.Type

internal class ProfileResponseAdapter : JsonAdapter.Factory {
    override fun create(type: Type, annotations: Set<Annotation>, moshi: Moshi): JsonAdapter<*>? {
        if (type != CommunityProfileResponse::class.java || annotations.isNotEmpty()) return null
        val delegate = moshi.nextAdapter<CommunityProfileResponse>(this, type, annotations)
        return object : JsonAdapter<CommunityProfileResponse>() {
            override fun fromJson(reader: JsonReader): CommunityProfileResponse? {
                val body = normalize(reader.readJsonValue()) as? Map<*, *>
                    ?: throw JsonDataException("Missing profile envelope")
                val data = body["data"] as? Map<*, *>
                if (body["success"] !is Boolean || body["code"] !is String || body["message"] !is String ||
                    (body["success"] == true && (data?.get("nickname") !is String ||
                        data["academyName"]?.let { it !is String } == true))) {
                    throw JsonDataException("Invalid profile response")
                }
                return delegate.fromJsonValue(body)
            }
            override fun toJson(writer: JsonWriter, value: CommunityProfileResponse?) = delegate.toJson(writer, value)
        }
    }

    private val separator = Regex("_+([a-z])")
    private fun normalize(value: Any?): Any? = when (value) {
        is List<*> -> value.map(::normalize)
        is Map<*, *> -> value.entries.associate { (key, item) ->
            separator.replace(key.toString()) { it.groupValues[1].uppercase() } to normalize(item)
        }
        else -> value
    }
}
