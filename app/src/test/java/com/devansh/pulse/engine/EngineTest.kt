package com.devansh.pulse.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineTest {
    private val min = 60_000L

    @Test fun mifflinMatchesReference() {
        // 30-year-old man, 80 kg, 180 cm → 10*80 + 6.25*180 − 150 + 5 = 1780
        assertEquals(1780.0, Calories.mifflinStJeor(Sex.MALE, 80.0, 180.0, 30), 0.01)
    }

    @Test fun activeNeverNegativeAndSubtractsBmr() {
        val bmr = 2400.0 // 100/h
        val buckets = listOf(
            Calories.HourBucket(90.0, 1.0),    // below BMR → 0
            Calories.HourBucket(400.0, 1.0),   // workout → 300
            Calories.HourBucket(60.0, 0.5),    // half hour elapsed → 10
            null,
        )
        val r = Calories.activeFromHourly(buckets, bmr)
        assertEquals(listOf(0.0, 300.0, 10.0, 0.0), r.hourly)
        assertEquals(310.0, r.total, 1e-9)
    }

    @Test fun strainIsBoundedAndMonotonic() {
        val easy = (0 until 60).map { HrPoint(it * min, 110) }
        val hard = (0 until 60).map { HrPoint(it * min, 170) }
        val e = Strain.compute(easy, 0, 60 * min, 60, 190, Sex.MALE)
        val h = Strain.compute(hard, 0, 60 * min, 60, 190, Sex.MALE)
        assertTrue(h.strain > e.strain)
        assertTrue(h.strain < 21.0)
        assertEquals(21.0 * (1 - Math.exp(-h.trimp / Strain.TAU)), h.strain, 1e-9)
    }

    @Test fun recoveryCalibratesThenScores() {
        val calibrating = Recovery.compute(Recovery.Input(60.0, 55, 90, 15.0, null, listOf(50.0), listOf(56.0), listOf(15.0)))
        assertNull(calibrating.score)
        val hist = listOf(48.0, 52.0, 50.0, 55.0, 45.0, 50.0)
        val good = Recovery.compute(Recovery.Input(70.0, 50, 100, 15.0, null, hist, listOf(56.0, 57.0, 55.0, 56.0, 58.0), listOf(15.0, 15.2, 14.8, 15.1)))
        val bad = Recovery.compute(Recovery.Input(32.0, 64, 55, 17.5, 0.9, hist, listOf(56.0, 57.0, 55.0, 56.0, 58.0), listOf(15.0, 15.2, 14.8, 15.1)))
        assertNotNull(good.score); assertNotNull(bad.score)
        assertTrue(good.score!! >= 67)
        assertTrue(bad.score!! <= 33)
    }

    @Test fun sleepNeedAddsStrainAndDebt() {
        assertEquals(450, Sleep.needMinutes(7.5, 5.0, 0, 0))
        // strain 18 → +40, debt 90 → +29.7, nap 30 → −30
        assertEquals(490, Sleep.needMinutes(7.5, 18.0, 90, 30))
    }

    @Test fun consistencyHandlesMidnight() {
        val day = 86_400_000L
        // Bedtimes 23:50 and 00:10 (20 min apart across midnight), same wake time.
        val nights = listOf((day - 10 * min) to (day + 7 * 60 * min), (2 * day + 10 * min) to (2 * day + 7 * 60 * min))
        val c = Sleep.consistency(nights, 0)!!
        assertTrue("was $c", c >= 90)
    }

    @Test fun coachBedtimeWrapsAroundMidnight() {
        val opts = Sleep.coach(480, 6 * 60, 0.9)
        assertEquals("Peak", opts[0].label)
        // 480 / 0.9 = 533 min in bed → 06:00 − 8h53 = 21:07
        assertEquals(21 * 60 + 7, opts[0].bedtimeMinutes)
    }

    @Test fun stressIgnoresMovement() {
        val hr = (0 until 10).map { HrPoint(it * min, 100) }
        val t = Stress.timeline(hr, 0, 10 * min, 60, 190, mapOf(0L to 500L), emptyList())
        assertNull(t[0].level)
        assertNotNull(t[1].level)
    }
}
