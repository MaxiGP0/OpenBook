package io.github.maxigp0.openbook.domain

import io.github.maxigp0.openbook.domain.model.PdfCrop
import io.github.maxigp0.openbook.domain.model.Point
import io.github.maxigp0.openbook.domain.model.Rect
import io.github.maxigp0.openbook.domain.model.Transform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransformTest {
    @Test
    fun translationScaleAndRotationMapPoints() {
        val translated = Transform.translation(10f, 20f).map(Point(1f, 2f))
        assertEquals(11f, translated.x, 0.001f)
        assertEquals(22f, translated.y, 0.001f)

        val scaled = Transform.scale(2f, 3f).map(Rect(0f, 0f, 10f, 10f))
        assertEquals(Rect(0f, 0f, 20f, 30f), scaled)

        val rotated = Transform.rotation(90f).map(Point(1f, 0f))
        assertEquals(0f, rotated.x, 0.001f)
        assertEquals(1f, rotated.y, 0.001f)
    }

    @Test
    fun rotationAndScaleAroundCenterKeepCenterFixed() {
        val center = Point(5f, 5f)
        val rotated = Transform.rotationAround(90f, center)

        val mappedCenter = rotated.map(center)
        assertEquals(5f, mappedCenter.x, 0.001f)
        assertEquals(5f, mappedCenter.y, 0.001f)

        val mapped = rotated.map(Point(6f, 5f))
        assertEquals(5f, mapped.x, 0.001f)
        assertEquals(6f, mapped.y, 0.001f)
    }

    @Test
    fun composeAppliesOtherFirst() {
        val transform = Transform.translation(10f, 0f).compose(Transform.scale(2f, 2f))
        val mapped = transform.map(Point(1f, 1f))
        assertEquals(12f, mapped.x, 0.001f)
        assertEquals(2f, mapped.y, 0.001f)
    }

    @Test
    fun inverseRestoresPointsAndHitTestUsesLocalBounds() {
        val transform = Transform.rotationAround(30f, Point(4f, 4f))
            .compose(Transform.translation(7f, -3f))
        val point = Point(2.5f, 8f)
        val restored = transform.inverse().map(transform.map(point))
        assertEquals(point.x, restored.x, 0.001f)
        assertEquals(point.y, restored.y, 0.001f)

        val translated = Transform.translation(10f, 0f)
        assertTrue(translated.hitTest(Point(12f, 2f), Rect(0f, 0f, 5f, 5f)))
        assertFalse(translated.hitTest(Point(2f, 2f), Rect(0f, 0f, 5f, 5f)))
    }

    @Test
    fun rotatedRectBoundsAreAxisAligned() {
        val bounds = Transform.rotation(90f).map(Rect(0f, 0f, 2f, 1f))
        assertEquals(-1f, bounds.left, 0.001f)
        assertEquals(0f, bounds.top, 0.001f)
        assertEquals(0f, bounds.right, 0.001f)
        assertEquals(2f, bounds.bottom, 0.001f)
    }

    @Test
    fun pdfCropNormalizesRotationAndSwapsDimensions() {
        val crop = PdfCrop(0f, 0f, 100f, 50f, 450).normalized()
        assertEquals(90, crop.normalizedRotation)
        assertEquals(50f, crop.rotatedWidth(), 0.001f)
        assertEquals(100f, crop.rotatedHeight(), 0.001f)
    }
}
