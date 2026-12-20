package com.nandu.harmonix.lyrics

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsPunjabiRomanizationTest {
  @Test
  fun romanizePunjabiConvertsIndependentVowelsAndDecomposedNukta() = runBlocking {
    val sample = "ਆ ਇ ਈ ਉ ਊ ਏ ਐ ਓ ਔ ਸ\u0A3C ਖ\u0A3C ਗ\u0A3C ਜ\u0A3C ਫ\u0A3C ਲ\u0A3C ਁ ਃ ੑ ੵ ੶"
    val out = LyricsUtils.romanizePunjabi(sample)
    assertFalse("Gurmukhi remained in: $out", out.any { it in '\u0A00'..'\u0A7F' })
  }

  @Test
  fun romanizePunjabiConvertsAddakWithDecomposedNukta() = runBlocking {
    val out = LyricsUtils.romanizePunjabi("ਅੱਜ ਸ\u0A3Cਹਿਰ ਆਇਆ")
    assertFalse("Gurmukhi remained in: $out", out.any { it in '\u0A00'..'\u0A7F' })
    assertTrue("Expected doubled consonant in '$out'", out.startsWith("ajj"))
  }

  @Test
  fun dandaPunctuationAloneDoesNotTriggerHindiDetection() {
    assertFalse(LyricsUtils.isHindi("ਆਜਾ ਸੋਹਣਿਆ।"))
    assertFalse(LyricsUtils.isHindi("ਵਾਹਿਗੁਰੂ ਜੀ ਕਾ ਖਾਲਸਾ॥"))
    assertTrue(LyricsUtils.isPunjabi("ਆਜਾ ਸੋਹਣਿਆ।"))
    assertTrue(LyricsUtils.isHindi("तुम ही हो।"))
  }
}
