package kr.bjj_oss.profile.model

import kr.bjj_oss.model.BELT_RANK
import kr.bjj_oss.model.BeltChange
import kr.bjj_oss.model.CommunityProfileInfo
import kr.bjj_oss.model.beltStripeCount

data class BeltPromotion private constructor(
    val previousRank: BELT_RANK,
    val rank: BELT_RANK,
    val previousStripes: Int,
    val stripes: Int,
) {
    val rankChanged get() = previousRank != rank

    companion object {
        /** 띠가 오르거나 같은 띠에서 그랄이 늘었을 때만 축하한다([BeltChange], 분석 belt_update와 같은 기준). */
        fun from(previous: CommunityProfileInfo, saved: CommunityProfileInfo): BeltPromotion? {
            val oldRank = previous.beltRank ?: return null
            val newRank = saved.beltRank ?: return null
            val change = BeltChange.of(oldRank, previous.beltStripe, newRank, saved.beltStripe)
            if (change != BeltChange.PROMOTION && change != BeltChange.STRIPE_UP) return null
            return BeltPromotion(oldRank, newRank, beltStripeCount(previous.beltStripe), beltStripeCount(saved.beltStripe))
        }
    }
}
