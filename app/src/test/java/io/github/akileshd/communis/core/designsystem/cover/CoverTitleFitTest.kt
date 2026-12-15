package io.github.akileshd.communis.core.designsystem.cover

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverTitleFitTest {
    @Test fun keepsFullSizeWhenTheWidestWordFits() {
        assertEquals(1f, CoverTitleFit.scale(widest = 200, available = 200))
        assertEquals(1f, CoverTitleFit.scale(widest = 0, available = 200))
    }

    @Test fun shrinksJustEnoughRoundingDown() {
        val s = CoverTitleFit.scale(widest = 300, available = 200)
        assertEquals(0.66f, s, 1e-6f)
        assertTrue(300 * s <= 200)
    }

    @Test fun neverBelowHalf() = assertEquals(CoverTitleFit.MIN, CoverTitleFit.scale(widest = 1_000, available = 100))
}
