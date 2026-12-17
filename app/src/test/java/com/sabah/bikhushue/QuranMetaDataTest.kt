package com.sabah.bikhushue

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuranMetaDataTest {

    @Test
    fun testQuranMetaData_surahCount() {
        assertEquals("Surahs in ARABIC_RUKUS should be 114", 114, QuranMetaData.ARABIC_RUKUS.size)
    }

    @Test
    fun testQuranMetaData_alFatihahRukus() {
        val fatihahRukus = QuranMetaData.ARABIC_RUKUS[1]
        assertEquals(listOf(7), fatihahRukus)
    }

    @Test
    fun testQuranMetaData_alBaqarahRukus() {
        val baqarahRukus = QuranMetaData.ARABIC_RUKUS[2]
        assertEquals(40, baqarahRukus?.size)
        assertEquals(286, baqarahRukus?.last())
    }

    @Test
    fun testQuranMetaData_totalArabicRuku() {
        val totalAlFatiha = QuranMetaData.getTotalArabicRuku(1)
        assertEquals(1, totalAlFatiha)
        val totalAlBaqarah = QuranMetaData.getTotalArabicRuku(2)
        assertEquals(40, totalAlBaqarah)
    }
}
