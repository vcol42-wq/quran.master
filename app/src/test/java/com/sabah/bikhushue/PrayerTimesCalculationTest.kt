package com.sabah.bikhushue

import com.batoulapps.adhan.CalculationMethod
import com.batoulapps.adhan.Coordinates
import com.batoulapps.adhan.PrayerTimes
import com.batoulapps.adhan.data.DateComponents
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.*

class PrayerTimesCalculationTest {

    @Test
    fun testPrayerTimes_makkahCoordinates() {
        val makkahCoords = Coordinates(21.4225, 39.8262)
        val dateComponents = DateComponents(2026, 8, 24)
        val params = CalculationMethod.UMM_AL_QURA.parameters

        val prayerTimes = PrayerTimes(makkahCoords, dateComponents, params)

        assertNotNull(prayerTimes.fajr)
        assertNotNull(prayerTimes.sunrise)
        assertNotNull(prayerTimes.dhuhr)
        assertNotNull(prayerTimes.asr)
        assertNotNull(prayerTimes.maghrib)
        assertNotNull(prayerTimes.isha)

        // Chronological order verification
        assertTrue("Fajr before Sunrise", prayerTimes.fajr.before(prayerTimes.sunrise))
        assertTrue("Sunrise before Dhuhr", prayerTimes.sunrise.before(prayerTimes.dhuhr))
        assertTrue("Dhuhr before Asr", prayerTimes.dhuhr.before(prayerTimes.asr))
        assertTrue("Asr before Maghrib", prayerTimes.asr.before(prayerTimes.maghrib))
        assertTrue("Maghrib before Isha", prayerTimes.maghrib.before(prayerTimes.isha))
    }

    @Test
    fun testPrayerTimes_riyadhCoordinates() {
        val riyadhCoords = Coordinates(24.7136, 46.6753)
        val dateComponents = DateComponents(2026, 8, 24)
        val params = CalculationMethod.UMM_AL_QURA.parameters

        val prayerTimes = PrayerTimes(riyadhCoords, dateComponents, params)

        assertNotNull(prayerTimes.fajr)
        assertNotNull(prayerTimes.maghrib)
        assertTrue(prayerTimes.maghrib.after(prayerTimes.fajr))
    }
}
