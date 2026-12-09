package com.devansh.pulse.engine

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Everything read from Health Connect for one calendar day (plus the night that ends on it). */
data class RawDay(
    val date: String,
    val dayStart: Long,
    val dayEnd: Long,
    val now: Long,
    val zoneOffsetMin: Int,
    val currentYear: Int,
    val steps: Long,
    val distanceKm: Double,
    val floors: Double,
    val totalKcal: Double?,
    val hourlyTotal: List<Calories.HourBucket?>,
    val deviceActiveKcal: Double?,
    val bmrRecordPerDay: Double?,
    val hr: List<HrPoint>,
    val restingHrRecord: Int?,
    val hrv: List<Pair<Long, Double>>,
    val resp: List<Pair<Long, Double>>,
    val spo2: Double?,
    val skinTempDelta: Double?,
    val vo2max: Double?,
    val weightKg: Double?,
    val bodyFatPct: Double?,
    val kcalIn: Double?,
    val hydrationL: Double?,
    val sleepSessions: List<SleepSessionIn>,
    val workouts: List<WorkoutIn>,
    val stepsPer5Min: Map<Long, Long>,
)

object DayEngine {
    private const val MIN = 60_000L

    data class Context(val restingHr: Int, val maxHr: Int, val weightKg: Double, val bmr: Double, val age: Int)

    fun context(raw: RawDay, profile: UserProfile, history: List<DayMetrics>, rhrToday: Int?): Context {
        val age = profile.age(raw.currentYear)
        val weight = raw.weightKg ?: history.lastOrNull { it.weightKg != null }?.weightKg ?: profile.weightKg
        val bmr = raw.bmrRecordPerDay?.takeIf { it in 800.0..4500.0 }
            ?: Calories.mifflinStJeor(profile.sex, weight, profile.heightCm, age)
        val baselineRhr = history.takeLast(30).mapNotNull { it.restingHr }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
        val rest = rhrToday ?: baselineRhr ?: 60
        val observedPeak = history.takeLast(120).mapNotNull { it.maxHrSeen }.filter { it in 120..220 }.maxOrNull() ?: 0
        val maxHr = profile.maxHrOverride ?: max(Strain.estimatedMaxHr(age), observedPeak)
        return Context(rest, max(maxHr, rest + 40), weight, bmr, age)
    }

    fun compute(raw: RawDay, profile: UserProfile, historyAll: List<DayMetrics>): DayMetrics {
        val history = historyAll.filter { it.date < raw.date }.sortedBy { it.date }.takeLast(Recovery.BASELINE_DAYS)
        val effectiveEnd = min(raw.now, raw.dayEnd)
        val complete = raw.now >= raw.dayEnd

        // ---------- Sleep: main session = longest that ends between 6 h before and 18 h after midnight ----------
        val candidates = raw.sleepSessions.filter { it.end in (raw.dayStart - 6 * 3_600_000L)..(raw.dayStart + 18 * 3_600_000L) }
        val main = candidates.maxByOrNull { it.end - it.start }?.takeIf { (it.end - it.start) >= 2 * 3_600_000L }
        val naps = candidates.filter { it !== main }
        val napMin = naps.sumOf { ((it.end - it.start) / MIN).toInt() }

        // ---------- Resting HR ----------
        val (sleepLowest, sleepAvg) = main?.let { Sleep.lowestAndAvgHr(raw.hr, it.start, it.end) } ?: (null to null)
        val rhr: Int?
        val rhrSource: String
        when {
            raw.restingHrRecord != null -> { rhr = raw.restingHrRecord; rhrSource = "Google Health" }
            sleepLowest != null -> { rhr = sleepLowest; rhrSource = "Lowest sleeping HR" }
            else -> { rhr = null; rhrSource = "" }
        }
        val ctx = context(raw, profile, history, rhr)

        // ---------- Calories ----------
        val hasHourly = raw.hourlyTotal.any { it != null && it.totalKcal > 0 }
        val elapsedFrac = (effectiveEnd - raw.dayStart).toDouble() / (raw.dayEnd - raw.dayStart)
        val active: Double
        val hourly: List<Double>
        val activeSrc: String
        when {
            hasHourly -> {
                val r = Calories.activeFromHourly(raw.hourlyTotal, ctx.bmr)
                active = r.total; hourly = r.hourly; activeSrc = "Total − BMR (hourly)"
            }
            raw.totalKcal != null && raw.totalKcal > 0 -> {
                active = Calories.activeFromDaily(raw.totalKcal, ctx.bmr, elapsedFrac); hourly = emptyList(); activeSrc = "Total − BMR (daily)"
            }
            raw.deviceActiveKcal != null -> { active = raw.deviceActiveKcal; hourly = emptyList(); activeSrc = "Device active calories" }
            else -> { active = 0.0; hourly = emptyList(); activeSrc = "No calorie data" }
        }
        val bmrSoFar = ctx.bmr * elapsedFrac.coerceIn(0.0, 1.0)

        // ---------- Strain & zones ----------
        val load = Strain.compute(raw.hr, raw.dayStart, effectiveEnd, ctx.restingHr, ctx.maxHr, profile.sex)

        // ---------- Workouts ----------
        val exThreshold = (ctx.restingHr + 0.2 * (ctx.maxHr - ctx.restingHr)).roundToInt()
        val workouts = raw.workouts.sortedBy { it.start }.map { w ->
            val wl = Strain.compute(raw.hr, w.start, w.end, ctx.restingHr, ctx.maxHr, profile.sex)
            val durMin = (w.end - w.start) / 60_000.0
            val hrKcal = Calories.heartRateActiveKcal(raw.hr, w.start, w.end, profile.sex, ctx.weightKg, ctx.age, ctx.bmr, exThreshold)
            val (kcal, src) = if (w.deviceTotalKcal != null && w.deviceTotalKcal > 0)
                max(0.0, w.deviceTotalKcal - ctx.bmr * durMin / 1440.0) to "Device total − BMR"
            else hrKcal to "Heart rate (Keytel)"
            WorkoutSummary(w.id, w.title, w.exerciseType, w.start, w.end, wl.strain, kcal, src, wl.avgHr, wl.maxHr, wl.zoneMinutes)
        }
        val hrActive = if (raw.hr.size > 10) raw.workouts.sumOf {
            Calories.heartRateActiveKcal(raw.hr, it.start, it.end, profile.sex, ctx.weightKg, ctx.age, ctx.bmr, exThreshold)
        } else null

        // ---------- Sleep summary ----------
        val sleep = main?.let { s ->
            val b = Sleep.summarize(s)
            val prior = history.lastOrNull()
            val recent = history.takeLast(3).mapNotNull { it.sleep }.map { it.asleepMin to it.needMin }
            val need = Sleep.needMinutes(profile.baseSleepNeedHours, prior?.strain, Sleep.debt(recent), napMin)
            val nights = history.takeLast(3).mapNotNull { it.sleep }.map { it.start to it.end } + (b.start to b.end)
            SleepSummary(
                start = b.start, end = b.end, inBedMin = b.inBedMin, asleepMin = b.asleepMin, awakeMin = b.awakeMin,
                lightMin = b.lightMin, deepMin = b.deepMin, remMin = b.remMin, hasStages = b.hasStages,
                efficiency = b.efficiency, needMin = need, performance = Sleep.performance(b.asleepMin, need),
                consistency = Sleep.consistency(nights, raw.zoneOffsetMin),
                debtMin = Sleep.debt(recent + (b.asleepMin to need)), napMin = napMin,
                disturbances = b.disturbances, lowestHr = sleepLowest, avgHr = sleepAvg,
            )
        }

        // ---------- HRV / respiration: prefer readings taken during the main sleep ----------
        fun avgIn(list: List<Pair<Long, Double>>): Double? {
            val inSleep = main?.let { s -> list.filter { it.first in s.start..s.end } } ?: emptyList()
            val use = inSleep.ifEmpty { list }
            return use.takeIf { it.isNotEmpty() }?.map { it.second }?.average()
        }
        val hrv = avgIn(raw.hrv)
        val resp = avgIn(raw.resp)

        // ---------- Recovery ----------
        val rec = Recovery.compute(
            Recovery.Input(
                hrv = hrv, rhr = rhr, sleepPerformance = sleep?.performance, resp = resp, skinTempDelta = raw.skinTempDelta,
                hrvHistory = history.mapNotNull { it.hrvMs },
                rhrHistory = history.mapNotNull { it.restingHr?.toDouble() },
                respHistory = history.mapNotNull { it.respRate },
            )
        )
        // No sleep and no HRV today → no fresh recovery.
        val recovery = if (main == null && hrv == null) null else rec.score

        // ---------- Stress (daily average of non-moving, awake windows) ----------
        val excluded = raw.sleepSessions.map { it.start..it.end } + raw.workouts.map { it.start..it.end }
        val stress = Stress.timeline(raw.hr, raw.dayStart, effectiveEnd, ctx.restingHr, ctx.maxHr, raw.stepsPer5Min, excluded)
        val levels = stress.mapNotNull { it.level }

        return DayMetrics(
            date = raw.date, computedAt = raw.now, complete = complete,
            steps = raw.steps, distanceKm = raw.distanceKm, floors = raw.floors,
            totalKcal = raw.totalKcal ?: 0.0, bmrKcal = bmrSoFar,
            bmrSource = if (raw.bmrRecordPerDay != null && raw.bmrRecordPerDay in 800.0..4500.0) "Google Health" else "Mifflin–St Jeor",
            activeKcal = active, activeKcalSource = activeSrc, deviceActiveKcal = raw.deviceActiveKcal,
            hrActiveKcal = hrActive, hourlyActiveKcal = hourly, kcalIn = raw.kcalIn, hydrationL = raw.hydrationL,
            restingHr = rhr, restingHrSource = rhrSource, hrvMs = hrv, respRate = resp, spo2 = raw.spo2,
            skinTempDeltaC = raw.skinTempDelta, vo2max = raw.vo2max, weightKg = raw.weightKg, bodyFatPct = raw.bodyFatPct,
            avgHr = load.avgHr, maxHrSeen = load.maxHr,
            strain = if (raw.hr.isEmpty()) null else load.strain, trimp = load.trimp, zoneMinutes = load.zoneMinutes,
            recovery = recovery, recoveryParts = rec.parts, sleep = sleep, workouts = workouts,
            avgStress = levels.takeIf { it.isNotEmpty() }?.average(),
            highStressMin = levels.count { it >= 2.0 } * 5,
            hrSampleCount = raw.hr.size,
        )
    }
}
