package kr.bjj_oss.data.repository

import kr.bjj_oss.model.AppError
import kr.bjj_oss.model.AppErrorKind
import kr.bjj_oss.model.BELT_RANK
import kr.bjj_oss.model.BELT_STRIPE
import kr.bjj_oss.model.BeltChange
import kr.bjj_oss.model.beltRankIndex
import kr.bjj_oss.model.beltStripeCount

/*
 * 여러 화면이 같이 쓰는 기록 모양(이벤트 사전 값). iOS develop의 AnalyticsEvent와 같은 이름 · 값을 쓴다.
 * 값은 사전에 있는 것만 싣는다 — 새 값이 GA에 새 분류로 쌓이지 않게.
 * 모듈 밖에 여는 것은 기록 함수(record*)와 [ErrorShownType]뿐이다.
 */

/** `error_shown`의 `error_type` 사전 값(iOS AnalyticsEvent+Error). 종류를 직접 정할 때 이 값만 쓴다. */
object ErrorShownType {
    const val NETWORK = "network"
    const val TIMEOUT = "timeout"
    const val SERVER = "server"
    const val NOT_FOUND = "not_found"
    const val FORBIDDEN = "forbidden"
    const val VALIDATION = "validation"
    const val UPLOAD = "upload"
    const val UNKNOWN = "unknown"
    const val WEBVIEW_LOAD = "webview_load"
}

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
    val saved = rank ?: return
    val belt = beltValue(saved) ?: return
    record("belt_update", mapOf(
        "change" to beltChangeValue(BeltChange.of(previousRank, previousStripe, saved, stripe)),
        "belt" to belt,
        "stripes" to beltStripeCount(stripe).toString(),
        "from" to from,
    ))
}

/** 사용자가 본 오류(`error_shown`). [type]을 주면 종류만 바꾸고 코드는 그대로 싣는다(사진 업로드 실패는 upload). */
fun AnalyticsRepository.recordErrorShown(error: AppError, type: String? = null, field: String? = null) {
    record("error_shown", errorShownParameters(error, type, field))
}

/** 서버 응답 없이 앱이 판단한 오류(입력 검사 등). [type]은 [ErrorShownType] 값. */
fun AnalyticsRepository.recordErrorShown(type: String, code: String? = null, field: String? = null) {
    record("error_shown", buildMap {
        put("error_type", type)
        code?.let { put("error_code", it) }
        field?.let { put("field", it) }
    })
}

/** 오류 → `error_type` · `error_code`(서버 코드, 없으면 HTTP 상태). 문구는 싣지 않는다. iOS errorShown(for:)와 같은 규칙. */
internal fun errorShownParameters(error: AppError, type: String? = null, field: String? = null): Map<String, String> {
    val mapped = when (error.kind) {
        AppErrorKind.NETWORK -> (if (error.timedOut) ErrorShownType.TIMEOUT else ErrorShownType.NETWORK) to null
        AppErrorKind.HTTP -> when {
            error.accountSuspension != null || error.serverCode == "U0017" -> ErrorShownType.FORBIDDEN
            // 앱이 아는 서버 코드는 HTTP 상태와 관계없이 server(iOS apiError). 모르는 코드 · 본문 없음만 상태로 가른다.
            error.serverCode in KNOWN_SERVER_CODES -> ErrorShownType.SERVER
            error.httpCode == 403 -> ErrorShownType.FORBIDDEN
            error.httpCode == 404 -> ErrorShownType.NOT_FOUND
            else -> ErrorShownType.SERVER
        } to (error.serverCode ?: error.httpCode?.toString())
        AppErrorKind.SERVER -> ErrorShownType.SERVER to (error.serverCode ?: error.httpCode?.toString())
        AppErrorKind.SERIALIZATION, AppErrorKind.UNKNOWN -> ErrorShownType.UNKNOWN to null
    }
    return buildMap {
        put("error_type", type ?: mapped.first)
        mapped.second?.let { put("error_code", it) }
        field?.let { put("field", it) }
    }
}

/** `belt_update`의 change 사전 값. 판정 기준은 [BeltChange](MY 승급 축하와 같음). */
internal fun beltChangeValue(change: BeltChange): String = when (change) {
    BeltChange.FIRST_SET -> "first_set"
    BeltChange.PROMOTION -> "promotion"
    BeltChange.STRIPE_UP -> "stripe_up"
    BeltChange.CORRECTION -> "correction"
}

/** 사용자 속성 `belt`와 같은 값(띠 소문자). 모르는 띠는 null. */
internal fun beltValue(rank: BELT_RANK?): String? =
    rank?.takeIf { beltRankIndex(it) >= 0 }?.name?.lowercase()

private val PHOTO_METHODS = setOf("album", "camera")

/** iOS APIErrorCode에 있는(앱이 아는) 서버 코드. U0017(정지)은 따로 forbidden. */
private val KNOWN_SERVER_CODES = setOf(
    "A0002", "A0003", "A0009", "A0010", "A0011",
    "R0002", "R0003", "R0004", "C0016",
    "U0002", "U0004", "U0005", "U0008", "U0011",
)
