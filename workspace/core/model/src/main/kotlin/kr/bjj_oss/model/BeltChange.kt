package kr.bjj_oss.model

/**
 * 띠 저장 전후 비교. MY 승급 축하 장면과 분석 `belt_update`의 change가 같은 기준을 쓴다.
 *
 * 띠가 오르면 [PROMOTION], 같은 띠에서 그랄만 늘면 [STRIPE_UP], 전에 띠가 없었으면 [FIRST_SET],
 * 내리거나 같으면 [CORRECTION].
 */
enum class BeltChange {
    FIRST_SET,
    PROMOTION,
    STRIPE_UP,
    CORRECTION,
    ;

    companion object {
        fun of(previousRank: BELT_RANK?, previousStripe: BELT_STRIPE?, rank: BELT_RANK, stripe: BELT_STRIPE?): BeltChange {
            val before = previousRank?.let(::beltRankIndex)?.takeIf { it >= 0 } ?: return FIRST_SET
            val after = beltRankIndex(rank).takeIf { it >= 0 } ?: return FIRST_SET
            return when {
                after > before -> PROMOTION
                after == before && beltStripeCount(stripe) > beltStripeCount(previousStripe) -> STRIPE_UP
                else -> CORRECTION
            }
        }
    }
}

/** [BELT_RANK_LIST]에서의 순서(화이트 0). 목록에 없는 값이면 -1. */
fun beltRankIndex(rank: BELT_RANK): Int = BELT_RANK_LIST.indexOfFirst { it.name == rank.name }

/** 그랄 수 0~4. 없거나 목록에 없는 값이면 0. */
fun beltStripeCount(stripe: BELT_STRIPE?): Int =
    stripe?.let { value -> BELT_STRIPE_LIST.indexOfFirst { it.name == value.name } }?.takeIf { it >= 0 } ?: 0
