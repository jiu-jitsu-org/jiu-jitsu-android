package kr.bjj_oss.data.repository

import kr.bjj_oss.model.AppError
import kr.bjj_oss.model.AppErrorKind
import kr.bjj_oss.model.BELT_RANK
import kr.bjj_oss.model.BELT_RANK_LIST
import kr.bjj_oss.model.BELT_STRIPE
import kr.bjj_oss.model.BELT_STRIPE_LIST

/*
 * 여러 화면이 같이 쓰는 기록 모양(이벤트 사전 값). iOS develop의 AnalyticsEvent와 같은 이름 · 값을 쓴다.
 * 값은 사전에 있는 것만 싣는다 — 새 값이 GA에 새 분류로 쌓이지 않게.
 */

/** MY 항목 저장 성공(`profile_edit`). [method]는 사진 · 인증 사진을 고른 방법(album · camera)일 때만. */
fun AnalyticsRepository.recordProfileEdit(section: String, action: String, method: String? = null) {
    record("profile_edit", buildMap {
        put("section", section)
        put("action", action)
        method?.takeIf { it in PHOTO_METHODS }?.let { put("method", it) }
    })
}

/** 띠 저장(`belt_update`). 저장된 띠가 없으면 남기지 않는다. [from]: my_profile · belt_prompt. */
fun AnalyticsRepository.recordBeltUpdate(
    previousRank: BELT_RANK?,
    previousStripe: BELT_STRIPE?,
    rank: BELT_RANK?,
    stripe: BELT_STRIPE?,
    from: String,
) {
    val belt = beltValue(rank) ?: return
    record("belt_update", mapOf(
        "change" to beltChange(previousRank, previousStripe, rank!!, stripe),
        "belt" to belt,
        "stripes" to stripeCount(stripe).toString(),
        "from" to from,
    ))
}

/** 사용자가 본 오류(`error_shown`). [type]을 주면 종류만 바꾸고 코드는 그대로 싣는다(사진 업로드 실패는 upload). */
fun AnalyticsRepository.recordErrorShown(error: AppError, type: String? = null, field: String? = null) {
    record("error_shown", errorShownParameters(error, type, field))
}

/** 서버 응답 없이 앱이 판단한 오류(입력 검사 등). */
fun AnalyticsRepository.recordErrorShown(type: String, code: String? = null, field: String? = null) {
    record("error_shown", buildMap {
        put("error_type", type)
        code?.let { put("error_code", it) }
        field?.let { put("field", it) }
    })
}

/** 오류 → `error_type` · `error_code`(서버 코드, 없으면 HTTP 상태). 문구는 싣지 않는다. iOS errorShown(for:)와 같은 규칙. */
fun errorShownParameters(error: AppError, type: String? = null, field: String? = null): Map<String, String> {
    val mapped = when (error.kind) {
        AppErrorKind.NETWORK -> (if (error.timedOut) "timeout" else "network") to null
        AppErrorKind.HTTP -> when {
            error.accountSuspension != null || error.serverCode == "U0017" -> "forbidden"
            // 앱이 아는 서버 코드는 HTTP 상태와 관계없이 server(iOS apiError). 모르는 코드 · 본문 없음만 상태로 가른다.
            error.serverCode in KNOWN_SERVER_CODES -> "server"
            error.httpCode == 403 -> "forbidden"
            error.httpCode == 404 -> "not_found"
            else -> "server"
        } to (error.serverCode ?: error.httpCode?.toString())
        AppErrorKind.SERVER -> "server" to (error.serverCode ?: error.httpCode?.toString())
        AppErrorKind.SERIALIZATION, AppErrorKind.UNKNOWN -> "unknown" to null
    }
    return buildMap {
        put("error_type", type ?: mapped.first)
        mapped.second?.let { put("error_code", it) }
        field?.let { put("field", it) }
    }
}

/** 띠 저장이 어떤 변화인가(`change`). 승급 · 그랄 올림은 MY 승급 축하 장면과 같은 기준, 내리거나 같으면 correction. */
fun beltChange(previousRank: BELT_RANK?, previousStripe: BELT_STRIPE?, rank: BELT_RANK, stripe: BELT_STRIPE?): String {
    val before = previousRank?.let(::rankIndex)?.takeIf { it >= 0 } ?: return "first_set"
    val after = rankIndex(rank).takeIf { it >= 0 } ?: return "first_set"
    return when {
        after > before -> "promotion"
        after == before && stripeCount(stripe) > stripeCount(previousStripe) -> "stripe_up"
        else -> "correction"
    }
}

/** 사용자 속성 `belt`와 같은 값(띠 소문자). 모르는 띠는 null. */
fun beltValue(rank: BELT_RANK?): String? =
    rank?.takeIf { rankIndex(it) >= 0 }?.name?.lowercase()

/** 그랄 수 0~4. 없으면 0. */
fun stripeCount(stripe: BELT_STRIPE?): Int =
    stripe?.let { value -> BELT_STRIPE_LIST.indexOfFirst { it.name == value.name } }?.takeIf { it >= 0 } ?: 0

private fun rankIndex(rank: BELT_RANK) = BELT_RANK_LIST.indexOfFirst { it.name == rank.name }

private val PHOTO_METHODS = setOf("album", "camera")

/** iOS APIErrorCode에 있는(앱이 아는) 서버 코드. U0017(정지)은 따로 forbidden. */
private val KNOWN_SERVER_CODES = setOf(
    "A0002", "A0003", "A0009", "A0010", "A0011",
    "R0002", "R0003", "R0004", "C0016",
    "U0002", "U0004", "U0005", "U0008", "U0011",
)
