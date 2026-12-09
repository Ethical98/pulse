package com.devansh.pulse.engine

import kotlin.math.abs
import kotlin.math.max

/**
 * "Health age" in the spirit of Whoop Age / Healthspan: chronological age shifted by how your last 30 days of
 * habits and fitness markers compare with evidence-based targets. Each factor's effect is capped so no single
 * metric dominates. This is a motivational estimate, not a medical measurement.
 */
object HealthAge {

    data class Factor(val name: String, val value: String, val years: Double, val target: String)

    data class Result(val healthAge: Double, val chronological: Int, val factors: List<Factor>) {
        val delta get() = healthAge - chronological
    }

    fun compute(days: List<DayMetrics>, profile: UserProfile, currentYear: Int): Result? {
        val age = profile.age(currentYear)
        val d = days.filter { it.complete }
        if (d.size < 7) return null
        val factors = mutableListOf<Factor>()
        val weeks = d.size / 7.0

        d.mapNotNull { it.restingHr }.takeIf { it.size >= 5 }?.average()?.let { rhr ->
            factors += Factor("Resting heart rate", "%.0f bpm".format(rhr), ((rhr - 60) * 0.15).coerceIn(-3.0, 3.0), "≤ 60 bpm")
        }
        d.mapNotNull { it.vo2max }.lastOrNull()?.let { vo2 ->
            val expected = if (profile.sex == Sex.MALE) 47.0 - 0.32 * (age - 20) else 39.0 - 0.27 * (age - 20)
            val rel = (vo2 - expected) / expected
            factors += Factor("VO₂ max", "%.1f".format(vo2), (-rel * 15).coerceIn(-5.0, 5.0), "≥ %.0f".format(expected))
        }
        d.mapNotNull { it.hrvMs }.takeIf { it.size >= 5 }?.average()?.let { hrv ->
            val expected = max(20.0, 62.0 - 0.75 * (age - 20))
            val rel = (hrv - expected) / expected
            factors += Factor("HRV (RMSSD)", "%.0f ms".format(hrv), (-rel * 4).coerceIn(-2.0, 2.0), "≥ %.0f ms".format(expected))
        }
        val steps = d.map { it.steps.toDouble() }.average()
        factors += Factor("Daily steps", "%,.0f".format(steps), ((8000 - steps) / 2000 * 0.75).coerceIn(-2.0, 2.5), "≥ 8,000")

        d.mapNotNull { it.sleep?.asleepMin }.takeIf { it.size >= 5 }?.average()?.let { m ->
            val h = m / 60.0
            val off = max(0.0, abs(h - 7.75) - 0.5)
            factors += Factor("Sleep duration", "%.1f h".format(h), (off * 1.2 - 0.5).coerceIn(-0.5, 2.5), "7–8.5 h")
        }
        d.mapNotNull { it.sleep?.consistency }.takeIf { it.size >= 5 }?.average()?.let { c ->
            factors += Factor("Sleep consistency", "%.0f%%".format(c), ((80 - c) / 10 * 0.5).coerceIn(-1.0, 2.0), "≥ 80%")
        }
        val moderatePerWeek = d.sumOf { it.zoneMinutes.getOrElse(0) { 0.0 } + it.zoneMinutes.getOrElse(1) { 0.0 } + it.zoneMinutes.getOrElse(2) { 0.0 } } / weeks
        factors += Factor("Zone 1–3 cardio", "%.0f min/wk".format(moderatePerWeek), ((150 - moderatePerWeek) / 50 * 0.6).coerceIn(-1.5, 2.5), "≥ 150 min/wk")
        val vigorousPerWeek = d.sumOf { it.zoneMinutes.getOrElse(3) { 0.0 } + it.zoneMinutes.getOrElse(4) { 0.0 } } / weeks
        factors += Factor("Zone 4–5 cardio", "%.0f min/wk".format(vigorousPerWeek), (-(minOf(vigorousPerWeek, 90.0) - 30) / 15 * 0.4).coerceIn(-1.5, 1.0), "≥ 30 min/wk")

        val total = factors.sumOf { it.years }.coerceIn(-12.0, 12.0)
        return Result(age + total, age, factors.sortedByDescending { abs(it.years) })
    }
}
