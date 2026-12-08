package kr.bjj_oss.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException

object ServerDateTimeParser {
    val seoul: ZoneId = ZoneId.of("Asia/Seoul")

    fun parse(raw: String?): Instant? {
        val value = raw?.trim()?.replace(' ', 'T') ?: return null
        return try {
            OffsetDateTime.parse(value).toInstant()
        } catch (_: DateTimeParseException) {
            try {
                LocalDateTime.parse(value).atZone(seoul).toInstant()
            } catch (_: DateTimeParseException) {
                runCatching { LocalDate.parse(value).atStartOfDay(seoul).toInstant() }.getOrNull()
            }
        }
    }
}
