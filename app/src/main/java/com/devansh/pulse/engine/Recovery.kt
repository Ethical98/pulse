package com.devansh.pulse.engine

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Recovery 0–100 % in the spirit of Whoop: today's physiology compared with your own 30-day baseline.
 *
 * Each signal becomes a z-score against your personal history (HRV in log space, as is standard for RMSSD):
 *   HRV ↑ good (weight .50) · RHR ↓ good (.20) · sleep performance (.20) · respiratory-rate deviation (.10)
 * Skin-temperature deviation > 0.5 °C (possible illness) applies a direct penalty.
 * Score = 100 · logistic(0.6 + 1.2·z): an average day lands ≈ 65 %, matching typical Whoop population means.
 * Fewer than [MIN_BASELINE_DAYS] days of history → "calibrating".
 */
object Recovery {
    const val MIN_BASELINE_DAYS = 4
    const val BASELINE_DAYS = 30

    data class Stats(val mean: Double, val sd: Double, val n: Int)

    fun stats(values: List<Double>, minSd: Double): Stats? {
        if (values.size < MIN_BASELINE_DAYS) return null
        val m = values.average()
        val sd = sqrt(values.sumOf { (it - m) * (it - m) } / max(1, values.size - 1))
        return Stats(m, max(sd, minSd), values.size)
    }

    data class Input(
        val hrv: Double?, val rhr: Int?, val sleepPerformance: Int?, val resp: Double?, val skinTempDelta: Double?,
        val hrvHistory: List<Double>, val rhrHistory: List<Double>, val respHistory: List<Double>,
    )

    data class Result(val score: Int?, val parts: RecoveryParts)

    fun compute(i: Input): Result {
        val hrvStats = stats(i.hrvHistory.filter { it > 0 }.map { ln(it) }, minSd = 0.06)
        val rhrStats = stats(i.rhrHistory, minSd = 1.5)
        val respStats = stats(i.respHistory, minSd = 0.4)

        val hrvZ = if (i.hrv != null && i.hrv > 0 && hrvStats != null) ((ln(i.hrv) - hrvStats.mean) / hrvStats.sd).clampZ() else null
        val rhrZ = if (i.rhr != null && rhrStats != null) (-(i.rhr - rhrStats.mean) / rhrStats.sd).clampZ() else null
        // Sleep performance: 85 % ≈ neutral, each 15 points ≈ 1 SD.
        val sleepZ = i.sleepPerformance?.let { ((it - 85) / 15.0).clampZ() }
        // Respiratory rate: any deviation from baseline (esp. upward) is a stress/illness signal.
        val respZ = if (i.resp != null && respStats != null) (-abs(i.resp - respStats.mean) / respStats.sd + 0.5).clampZ() else null
        val tempPenalty = i.skinTempDelta?.let { if (abs(it) > 0.5) (abs(it) - 0.5) * 1.5 else 0.0 } ?: 0.0

        val calibrating = hrvStats == null && rhrStats == null
        val weighted = listOfNotNull(hrvZ?.let { it to 0.5 }, rhrZ?.let { it to 0.2 }, sleepZ?.let { it to 0.2 }, respZ?.let { it to 0.1 })
        val parts = RecoveryParts(hrvZ, rhrZ, sleepZ, respZ, tempPenalty, calibrating)
        if (calibrating || weighted.isEmpty()) return Result(null, parts)

        val wSum = weighted.sumOf { it.second }
        val z = weighted.sumOf { it.first * it.second } / wSum - tempPenalty
        val score = (100.0 / (1.0 + exp(-(0.6 + 1.2 * z)))).roundToInt().coerceIn(1, 99)
        return Result(score, parts)
    }

    private fun Double.clampZ() = coerceIn(-3.0, 3.0)

    fun zone(score: Int?): String = when {
        score == null -> "Calibrating"
        score >= 67 -> "Green"
        score >= 34 -> "Yellow"
        else -> "Red"
    }

    fun advice(score: Int?): String = when {
        score == null -> "Wear your Fitbit Air to sleep for a few nights so Pulse can learn your baseline."
        score >= 67 -> "You're primed. A good day to push intensity or go for a PR."
        score >= 34 -> "Moderately recovered. Train, but keep the hardest efforts short."
        else -> "Your body is under strain. Prioritise active recovery, hydration and an early night."
    }
}
