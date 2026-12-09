package io.github.maxigp0.openbook.domain

import io.github.maxigp0.openbook.domain.policy.PageAppendPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageAppendPolicyTest {
    private val policy = PageAppendPolicy()
    private val minFling = 1_000f

    @Test
    fun promotesAtTheExactThresholds() {
        assertTrue(
            policy.shouldPromote(
                visibleFraction = 0.50f,
                velocity = 500f,
                dwellMs = 300,
                minFlingVelocity = minFling
            )
        )
        assertTrue(
            policy.shouldPromote(
                visibleFraction = 0.90f,
                velocity = -500f,
                dwellMs = 600,
                minFlingVelocity = minFling
            )
        )
    }

    @Test
    fun rejectsFastLowOrShortGestures() {
        assertFalse(
            policy.shouldPromote(0.49f, 500f, 300, minFling)
        )
        assertFalse(
            policy.shouldPromote(0.80f, 501f, 300, minFling)
        )
        assertFalse(
            policy.shouldPromote(0.80f, 200f, 299, minFling)
        )
    }

    @Test
    fun onlyOnePromotionPerGesture() {
        assertFalse(
            policy.shouldPromote(
                visibleFraction = 0.90f,
                velocity = 0f,
                dwellMs = 500,
                minFlingVelocity = minFling,
                alreadyPromotedThisGesture = true
            )
        )
    }

    @Test
    fun debounceBlocksImmediateSecondPromotion() {
        assertTrue(policy.canPromoteNow(nowMs = 1_000L, lastPromotionMs = 500L))
        assertFalse(policy.canPromoteNow(nowMs = 999L, lastPromotionMs = 500L))
        assertTrue(policy.canPromoteNow(nowMs = 999L, lastPromotionMs = -1L))
    }
}
