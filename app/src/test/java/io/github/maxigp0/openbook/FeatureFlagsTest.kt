package io.github.maxigp0.openbook

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeatureFlagsTest {
    @Test
    fun phase0aApprovedConfiguration() {
        assertEquals(2.0f, FeatureFlags.maxZoom, 0.001f)
        assertEquals(0.75f, FeatureFlags.renderScale, 0.001f)
        assertTrue(FeatureFlags.extraLayers)
        assertEquals(0, FeatureFlags.pageCap)
    }
}
