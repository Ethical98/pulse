package com.devansh.pulse.engine

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Sleep analytics modelled on Whoop's Sleep Performance / Sleep Coach:
 *  need = baseline + strain adjustment + recovered share of recent debt − naps
 *  performance = time asleep / need
 *  consistency = how similar bed & wake times were over the last 4 nights
 */
object Sleep {
    private const val MIN = 60_000L

    /** Share of the rolling 3-night debt added to tonight's need (debt is repaid gradually, not all at once). */
    const val DEBT_REPAY_SHARE = 0.33
    /** Minutes of extra need per strain point above 8 (≈ +52 min at strain 21). */
    const val STRAIN_MIN_PER_POINT = 4.0

    data class Basic(
        val start: Long, val end: Long,
        val inBedMin: Int, val asleepMin: Int, val awakeMin: Int,
        val lightMin: Int, val deepMin: Int, val remMin: Int,
        val hasStages: Boolean, val efficiency: Double, val disturbances: Int,
    )

    fun summarize(s: SleepSessionIn): Basic {
        val inBed = ((s.end - s.start) / MIN).toInt()
        if (s.stages.isEmpty()) {
            return Basic(s.start, s.end, inBed, inBed, 0, 0, 0, 0, false, 1.0, 0)
        }
        var awake = 0L; var light = 0L; var deep = 0L; var rem = 0L; var asleepGeneric = 0L
        var disturbances = 0
        val sorted = s.stages.sortedBy { it.start }
        sorted.forEachIndexed { i, seg ->
            val d = max(0L, seg.end - seg.start)
            when (seg.stage) {
                SleepStage.AWAKE -> {
                    awake += d
                    // A wake bout between two sleep segments counts as a disturbance.
                    if (i > 0 && i < sorted.lastIndex) disturbances++
                }
                SleepStage.LIGHT -> light += d
                SleepStage.DEEP -> deep += d
                SleepStage.REM -> rem += d
                SleepStage.ASLEEP -> asleepGeneric += d
            }
        }
        val asleep = light + deep + rem + asleepGeneric
        val hasStages = (deep + rem + light) > 0
        val eff = if (inBed > 0) (asleep / MIN).toDouble() / inBed else 0.0
        return Basic(
            s.start, s.end, inBed, (asleep / MIN).toInt(), (awake / MIN).toInt(),
            (light / MIN).toInt(), (deep / MIN).toInt(), (rem / MIN).toInt(),
            hasStages, eff.coerceIn(0.0, 1.0), disturbances,
        )
    }

    /** Sleep need (minutes) for the night that follows a day with [priorStrain]. */
    fun needMinutes(baseHours: Double, priorStrain: Double?, recentDebtMin: Int, napMin: Int): Int {
        val strainAdj = max(0.0, (priorStrain ?: 0.0) - 8.0) * STRAIN_MIN_PER_POINT
        val debtAdj = recentDebtMin * DEBT_REPAY_SHARE
        return (baseHours * 60 + strainAdj + debtAdj - napMin).roundToInt().coerceAtLeast(240)
    }

    fun performance(asleepMin: Int, needMin: Int): Int =
        if (needMin <= 0) 0 else min(100.0, 100.0 * asleepMin / needMin).roundToInt()

    /**
     * Consistency 0–100 from the circular spread of bed and wake clock-times over recent nights.
     * 0 min spread → 100, ~60 min spread → ~45. Needs at least 2 nights.
     */
    fun consistency(nights: List<Pair<Long, Long>>, zoneOffsetMin: Int): Int? {
        if (nights.size < 2) return null
        fun clockMin(t: Long) = (((t / MIN + zoneOffsetMin) % 1440) + 1440) % 1440
        val bed = nights.map { clockMin(it.first).toDouble() }
        val wake = nights.map { clockMin(it.second).toDouble() }
        val spread = (circularSd(bed) + circularSd(wake)) / 2.0
        return (100.0 - spread * 0.9).roundToInt().coerceIn(0, 100)
    }

    /** SD of clock times in minutes, unwrapped around midnight. */
    private fun circularSd(mins: List<Double>): Double {
        val ref = mins.first()
        val unwrapped = mins.map { m ->
            var d = m - ref
            if (d > 720) d -= 1440
            if (d < -720) d += 1440
            ref + d
        }
        val mean = unwrapped.average()
        return sqrt(unwrapped.sumOf { (it - mean) * (it - mean) } / unwrapped.size)
    }

    /** Rolling sleep debt: sum of nightly shortfalls (need − asleep) over the last nights, never negative per night. */
    fun debt(nights: List<Pair<Int, Int>>): Int = nights.sumOf { (asleep, need) -> max(0, need - asleep) }

    data class CoachOption(val label: String, val pct: Int, val bedtimeMinutes: Int, val sleepMin: Int)

    /**
     * Bedtime recommendations for a target wake time. Time in bed = sleep / efficiency.
     * Returns clock minutes after midnight for Peak (100%), Perform (85%) and Get by (70%).
     */
    fun coach(needMin: Int, wakeMinutes: Int, avgEfficiency: Double): List<CoachOption> {
        val eff = avgEfficiency.coerceIn(0.75, 0.98)
        return listOf("Peak" to 100, "Perform" to 85, "Get by" to 70).map { (label, pct) ->
            val sleepMin = (needMin * pct / 100.0).roundToInt()
            val bedMin = (sleepMin / eff).roundToInt()
            val bedtime = ((wakeMinutes - bedMin) % 1440 + 1440) % 1440
            CoachOption(label, pct, bedtime, sleepMin)
        }
    }

    fun lowestAndAvgHr(hr: List<HrPoint>, start: Long, end: Long): Pair<Int?, Int?> {
        val inSleep = hr.filter { it.t in start until end }.map { it.bpm }
        if (inSleep.isEmpty()) return null to null
        // Lowest = mean of the lowest 5% of readings, robust to single outliers.
        val sorted = inSleep.sorted()
        val n = max(1, sorted.size / 20)
        return sorted.take(n).average().roundToInt() to inSleep.average().roundToInt()
    }

    fun fmtClock(minutes: Int): String {
        val m = ((minutes % 1440) + 1440) % 1440
        val h = m / 60; val mm = m % 60
        val ampm = if (h < 12) "AM" else "PM"
        val h12 = if (h % 12 == 0) 12 else h % 12
        return "%d:%02d %s".format(h12, mm, ampm)
    }

    fun fmtDur(min: Int): String = "${abs(min) / 60}h ${"%02d".format(abs(min) % 60)}m"
}
