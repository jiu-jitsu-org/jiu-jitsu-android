package kr.bjj_oss.model

import org.junit.Assert.assertEquals
import org.junit.Test

/** MY 승급 축하와 분석 belt_update가 같이 쓰는 띠 변화 판정. */
class BeltChangeTest {
    @Test fun beltChangeFollowsPromotionRules() {
        assertEquals(BeltChange.FIRST_SET, BeltChange.of(null, null, BELT_RANK.WHITE(), BELT_STRIPE.STRIPE_0()))
        assertEquals(BeltChange.PROMOTION, BeltChange.of(BELT_RANK.WHITE(), BELT_STRIPE.STRIPE_4(), BELT_RANK.BLUE(), BELT_STRIPE.STRIPE_0()))
        assertEquals(BeltChange.STRIPE_UP, BeltChange.of(BELT_RANK.BLUE(), BELT_STRIPE.STRIPE_1(), BELT_RANK.BLUE(), BELT_STRIPE.STRIPE_2()))
        assertEquals(BeltChange.STRIPE_UP, BeltChange.of(BELT_RANK.BLUE(), null, BELT_RANK.BLUE(), BELT_STRIPE.STRIPE_1()))
        assertEquals(BeltChange.CORRECTION, BeltChange.of(BELT_RANK.PURPLE(), BELT_STRIPE.STRIPE_0(), BELT_RANK.BLUE(), BELT_STRIPE.STRIPE_4()))
        assertEquals(BeltChange.CORRECTION, BeltChange.of(BELT_RANK.BLUE(), BELT_STRIPE.STRIPE_2(), BELT_RANK.BLUE(), BELT_STRIPE.STRIPE_1()))
        assertEquals(BeltChange.CORRECTION, BeltChange.of(BELT_RANK.BLUE(), BELT_STRIPE.STRIPE_2(), BELT_RANK.BLUE(), BELT_STRIPE.STRIPE_2()))
    }

    @Test fun stripeCountsFollowCanonicalOrder() {
        assertEquals(0, beltStripeCount(null))
        assertEquals(3, beltStripeCount(BELT_STRIPE.STRIPE_3()))
        assertEquals(4, beltRankIndex(BELT_RANK.BLACK()))
    }
}
