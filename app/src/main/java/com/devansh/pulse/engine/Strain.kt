package com.devansh.pulse.engine

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Cardiovascular strain on Whoop's 0–21 scale.
 *
 * Load = Banister TRIMP (1991) using heart-rate reserve (Karvonen):
 *   HRr = (HR − HRrest) / (HRmax − HRrest)
 *   TRIMP += minutes · HRr · a · e^(b·HRr)     (a,b = 0.64,1.92 men; 0.86,1.67 women)
 * Strain = 21 · (1 − e^(−TRIMP / τ)) — a saturating (logarithmic-feel) curve like Whoop's: easy to go 0→10,
 * very hard to go 18→21. τ is calibrated so a sedentary day ≈ 5–7, a 1 h moderate run day ≈ 12–14,
 * a long hard session day ≈ 17–19.
 */
object Strain {
    const val TAU = 170.0
    const val MAX_STRAIN = 21.0
    private const val MAX_GAP_MIN = 5.0

    /** Zone lower bounds as fraction of HR reserve: Z1 50%, Z2 60%, Z3 70%, Z4 80%, Z5 90%. */
    val ZONE_FLOORS = doubleArrayOf(0.5, 0.6, 0.7, 0.8, 0.9)

    fun estimatedMaxHr(age: Int): Int = (208 - 0.7 * age).roundToInt()  // Tanaka et al. 2001

    data class Load(
        val trimp: Double,
        val strain: Double,
        val zoneMinutes: List<Double>,
        val avgHr: Int?,
        val maxHr: Int?,
    )

    fun strainFromTrimp(trimp: Double): Double = MAX_STRAIN * (1 - exp(-max(0.0, trimp) / TAU))

    fun compute(samples: List<HrPoint>, from: Long, to: Long, restingHr: Int, maxHr: Int, sex: Sex): Load {
        val pts = samples.filter { it.t in from until to }.sortedBy { it.t }
        val zones = DoubleArray(5)
        if (pts.size < 2) return Load(0.0, strainFromTrimp(0.0), zones.toList(), pts.firstOrNull()?.bpm, pts.firstOrNull()?.bpm)
        val reserve = max(20, maxHr - restingHr).toDouble()
        val (a, b) = if (sex == Sex.MALE) 0.64 to 1.92 else 0.86 to 1.67
        var trimp = 0.0
        var weighted = 0.0
        var totalMin = 0.0
        for (i in 0 until pts.size - 1) {
            val dt = ((pts[i + 1].t - pts[i].t) / 60_000.0).coerceAtMost(MAX_GAP_MIN)
            if (dt <= 0) continue
            val hr = (pts[i].bpm + pts[i + 1].bpm) / 2.0
            val hrr = ((hr - restingHr) / reserve).coerceIn(0.0, 1.1)
            trimp += dt * hrr * a * exp(b * hrr)
            weighted += hr * dt
            totalMin += dt
            val z = zoneIndex(hrr)
            if (z >= 0) zones[z] += dt
        }
        return Load(
            trimp = trimp,
            strain = strainFromTrimp(trimp),
            zoneMinutes = zones.toList(),
            avgHr = if (totalMin > 0) (weighted / totalMin).roundToInt() else null,
            maxHr = pts.maxOf { it.bpm },
        )
    }

    fun zoneIndex(hrr: Double): Int {
        for (i in ZONE_FLOORS.indices.reversed()) if (hrr >= ZONE_FLOORS[i]) return i
        return -1
    }

    fun zoneBpm(restingHr: Int, maxHr: Int): List<IntRange> {
        val r = maxHr - restingHr
        return ZONE_FLOORS.mapIndexed { i, f ->
            val lo = (restingHr + f * r).roundToInt()
            val hi = if (i == 4) maxHr else (restingHr + ZONE_FLOORS[i + 1] * r).roundToInt() - 1
            lo..hi
        }
    }

    /** Whoop-style "Strain Coach" target band from today's recovery. */
    fun targetFor(recovery: Int?): ClosedFloatingPointRange<Double> = when {
        recovery == null -> 10.0..14.0
        recovery >= 67 -> 14.0..18.0
        recovery >= 34 -> 10.0..14.0
        else -> 4.0..10.0
    }

    fun label(strain: Double): String = when {
        strain < 10 -> "Light"
        strain < 14 -> "Moderate"
        strain < 18 -> "High"
        else -> "All out"
    }
}
