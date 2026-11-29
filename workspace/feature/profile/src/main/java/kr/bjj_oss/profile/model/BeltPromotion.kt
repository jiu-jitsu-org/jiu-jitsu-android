package kr.bjj_oss.profile.model

import kr.bjj_oss.model.BELT_RANK
import kr.bjj_oss.model.BELT_RANK_LIST
import kr.bjj_oss.model.BELT_STRIPE
import kr.bjj_oss.model.BELT_STRIPE_LIST
import kr.bjj_oss.model.CommunityProfileInfo

data class BeltPromotion private constructor(
    val previousRank: BELT_RANK,
    val rank: BELT_RANK,
    val previousStripes: Int,
    val stripes: Int,
) {
    val rankChanged get() = previousRank != rank

    companion object {
        fun from(previous: CommunityProfileInfo, saved: CommunityProfileInfo): BeltPromotion? {
            val oldRank = previous.beltRank ?: return null
            val newRank = saved.beltRank ?: return null
            val rankChange = BELT_RANK_LIST.indexOf(newRank) - BELT_RANK_LIST.indexOf(oldRank)
            val oldCount = stripeCount(previous.beltStripe)
            val newCount = stripeCount(saved.beltStripe)
            if (rankChange < 0 || (rankChange == 0 && newCount <= oldCount)) return null
            return BeltPromotion(oldRank, newRank, oldCount, newCount)
        }

        private fun stripeCount(stripe: BELT_STRIPE?) = BELT_STRIPE_LIST.indexOf(stripe).coerceAtLeast(0)
    }
}
