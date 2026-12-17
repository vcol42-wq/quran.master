package com.sabah.bikhushue

import com.sabah.bikhushue.utils.QuranTextMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuranTextMatcherTest {

    @Test
    fun testNormalize_removesTashkeelAndNormalizesHamza() {
        val original = "بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ"
        val normalized = QuranTextMatcher.normalize(original)
        assertEquals("بسم الله الرحمن الرحيم", normalized)
    }

    @Test
    fun testNormalize_normalizesTaaMarbutaAndYaa() {
        val original = "الصَّلَوٰةُ وَالزَّكَوٰةُ عَلَىٰ"
        val normalized = QuranTextMatcher.normalize(original)
        assertEquals("الصلوه والزكوه علي", normalized)
    }

    @Test
    fun testCalculateSimilarity_exactMatchReturnsOne() {
        val v1 = "قُلْ هُوَ اللَّهُ أَحَدٌ"
        val v2 = "قل هو الله احد"
        val similarity = QuranTextMatcher.calculateSimilarity(v1, v2)
        assertEquals(1.0, similarity, 0.001)
    }

    @Test
    fun testCalculateSimilarity_partialMatchReturnsHighScore() {
        val spoken = "قل هو الله احد الله الصمد"
        val expected = "قُلْ هُوَ اللَّهُ أَحَدٌ"
        val similarity = QuranTextMatcher.calculateSimilarity(spoken, expected)
        assertTrue("Similarity should be > 0.5", similarity > 0.5)
    }

    @Test
    fun testCalculateSimilarity_emptyReturnsZero() {
        val similarity = QuranTextMatcher.calculateSimilarity("", "الحمد لله")
        assertEquals(0.0, similarity, 0.001)
    }
}
