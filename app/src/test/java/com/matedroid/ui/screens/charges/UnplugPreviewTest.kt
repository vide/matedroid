package com.matedroid.ui.screens.charges

import org.junit.Assert.assertEquals
import org.junit.Test

class UnplugPreviewTest {

    @Test
    fun `a position between now and the limit maps to the level under the finger`() {
        assertEquals(73, barFractionToUnplugLevel(0.731f, currentLevel = 65, targetLevel = 80))
    }

    @Test
    fun `positions the charge cannot reach are clamped`() {
        assertEquals(65, barFractionToUnplugLevel(0.1f, currentLevel = 65, targetLevel = 80))
        assertEquals(80, barFractionToUnplugLevel(0.95f, currentLevel = 65, targetLevel = 80))
    }

    @Test
    fun `time is proportional to the charge left`() {
        assertEquals(0.5, hoursUntilLevel(70, 60, 80, hoursToTarget = 1.0), 1e-9)
    }

    @Test
    fun `ends match now and the estimated end`() {
        assertEquals(0.0, hoursUntilLevel(65, 65, 80, hoursToTarget = 1.03), 0.0)
        assertEquals(1.03, hoursUntilLevel(80, 65, 80, hoursToTarget = 1.03), 0.0)
    }

    @Test
    fun `nothing left to charge takes no time`() {
        assertEquals(0.0, hoursUntilLevel(80, 80, 80, hoursToTarget = 1.0), 0.0)
    }
}
