package com.devansh.pulse.engine

import kotlin.math.max

/**
 * Stress monitor on Whoop's 0–3 scale.
 * For each 5-minute window that is not sleep, not a workout and not walking (steps under a threshold),
 * stress rises with how far heart rate sits above resting, as a share of heart-rate reserve:
 *   HRr 5 % → 0 (calm), HRr 30 % → 3 (high).
 * Movement windows are excluded so walking isn't mistaken for stress.
 */
object Stress {
    const val WINDOW_MS = 5 * 60_000L
    const val STEP_LIMIT_PER_WINDOW = 120

    fun timeline(
        hr: List<HrPoint>,
        from: Long,
        to: Long,
        restingHr: Int,
        maxHr: Int,
        stepsPerWindow: Map<Long, Long>,
        excluded: List<LongRange>,
    ): List<StressPoint> {
        val reserve = max(20, maxHr - restingHr).toDouble()
        val sorted = hr.filter { it.t in from until to }.sortedBy { it.t }
        val out = ArrayList<StressPoint>()
        var idx = 0
        var w = from - (from % WINDOW_MS)
        while (w < to) {
            val wEnd = w + WINDOW_MS
            while (idx < sorted.size && sorted[idx].t < w) idx++
            var sum = 0.0; var n = 0; var j = idx
            while (j < sorted.size && sorted[j].t < wEnd) { sum += sorted[j].bpm; n++; j++ }
            val blocked = excluded.any { w < it.last && wEnd > it.first } ||
                (stepsPerWindow[w] ?: 0L) > STEP_LIMIT_PER_WINDOW
            val level = if (n == 0 || blocked) null else {
                val hrr = (sum / n - restingHr) / reserve
                ((hrr - 0.05) / 0.25 * 3.0).coerceIn(0.0, 3.0)
            }
            out += StressPoint(w, level)
            w = wEnd
        }
        return out
    }

    fun label(level: Double?): String = when {
        level == null -> "—"
        level < 1.0 -> "Low"
        level < 2.0 -> "Medium"
        else -> "High"
    }
}
