package com.devansh.pulse.engine

import kotlin.math.max

/**
 * Active-energy maths.
 *
 * Industry convention (Apple Health, Garmin, Polar, Whoop): active energy = total energy − resting (basal) energy,
 * evaluated per interval and floored at zero so quiet intervals never go negative.
 * Google Health / Fitbit exposes only *total* calories, which already include BMR, so we back BMR out hour by hour.
 */
object Calories {

    /** Mifflin–St Jeor (1990): the most accurate predictive BMR equation for healthy adults (ADA review, 2005). */
    fun mifflinStJeor(sex: Sex, weightKg: Double, heightCm: Double, age: Int): Double {
        val base = 10.0 * weightKg + 6.25 * heightCm - 5.0 * age
        return if (sex == Sex.MALE) base + 5.0 else base - 161.0
    }

    /** One hour of total energy as reported by the device. [elapsedFraction] < 1 for the hour in progress. */
    data class HourBucket(val totalKcal: Double, val elapsedFraction: Double)

    data class ActiveResult(val hourly: List<Double>, val total: Double)

    /**
     * Per-hour active calories = max(0, total_h − BMR/24 · elapsed). Missing hours (no data) count as 0 active.
     */
    fun activeFromHourly(buckets: List<HourBucket?>, bmrPerDay: Double): ActiveResult {
        val bmrPerHour = bmrPerDay / 24.0
        val hourly = buckets.map { b ->
            if (b == null || b.totalKcal <= 0.0) 0.0
            else max(0.0, b.totalKcal - bmrPerHour * b.elapsedFraction.coerceIn(0.0, 1.0))
        }
        return ActiveResult(hourly, hourly.sum())
    }

    /** Daily fallback when no hourly buckets are available. */
    fun activeFromDaily(totalKcal: Double, bmrPerDay: Double, elapsedFractionOfDay: Double): Double =
        max(0.0, totalKcal - bmrPerDay * elapsedFractionOfDay.coerceIn(0.0, 1.0))

    /**
     * Heart-rate energy expenditure, Keytel et al. 2005 (J Sports Sci 23:289), gross kcal/min without VO2max.
     * Valid for moderate-to-vigorous exercise (roughly HR 90–180); we only apply it above an exercise threshold.
     */
    fun keytelKcalPerMin(sex: Sex, hr: Double, weightKg: Double, age: Int): Double {
        val kj = if (sex == Sex.MALE)
            -55.0969 + 0.6309 * hr + 0.1988 * weightKg + 0.2017 * age
        else
            -20.4022 + 0.4472 * hr - 0.1263 * weightKg + 0.074 * age
        return max(0.0, kj / 4.184)
    }

    /**
     * Active kcal from heart rate over a window: integrates Keytel above [thresholdBpm] and subtracts resting energy
     * for those minutes. Gaps longer than 5 min are not bridged.
     */
    fun heartRateActiveKcal(
        samples: List<HrPoint>,
        from: Long,
        to: Long,
        sex: Sex,
        weightKg: Double,
        age: Int,
        bmrPerDay: Double,
        thresholdBpm: Int,
    ): Double {
        val pts = samples.filter { it.t in from until to }.sortedBy { it.t }
        if (pts.size < 2) return 0.0
        val bmrPerMin = bmrPerDay / 1440.0
        var kcal = 0.0
        for (i in 0 until pts.size - 1) {
            val dtMin = ((pts[i + 1].t - pts[i].t) / 60_000.0).coerceAtMost(5.0)
            if (dtMin <= 0) continue
            val hr = (pts[i].bpm + pts[i + 1].bpm) / 2.0
            if (hr < thresholdBpm) continue
            kcal += max(0.0, keytelKcalPerMin(sex, hr, weightKg, age) - bmrPerMin) * dtMin
        }
        return kcal
    }
}
