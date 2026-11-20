package com.nandu.harmonix.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SchemeBuilderTest {

    @Test
    fun testHueExtraction() {
        // Pure red #FF0000 -> hue 0
        assertEquals(0, HarmonixSchemeBuilder.hueOf("#FF0000"))
        // Pure green #00FF00 -> hue 120
        assertEquals(120, HarmonixSchemeBuilder.hueOf("#00FF00"))
        // Pure blue #0000FF -> hue 240
        assertEquals(240, HarmonixSchemeBuilder.hueOf("#0000FF"))
    }

    @Test
    fun testAchromaticDetection() {
        // Pure grey is achromatic
        assertTrue(HarmonixSchemeBuilder.isAchromatic("#808080"))
        assertTrue(HarmonixSchemeBuilder.isAchromatic("#121212"))
        assertTrue(HarmonixSchemeBuilder.isAchromatic("#FFFFFF"))
        assertTrue(HarmonixSchemeBuilder.isAchromatic("#000000"))

        // Saturated colors are NOT achromatic
        assertFalse(HarmonixSchemeBuilder.isAchromatic("#C9FB00")) // LastWave Lime
        assertFalse(HarmonixSchemeBuilder.isAchromatic("#1ED760")) // Spotify Green
        assertFalse(HarmonixSchemeBuilder.isAchromatic("#E03030")) // Crimson
    }
}
