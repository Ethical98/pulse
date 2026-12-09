package com.devansh.pulse.data

import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.BasalMetabolicRateRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.FloorsClimbedRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.RespiratoryRateRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SkinTemperatureRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.Vo2MaxRecord
import androidx.health.connect.client.records.WeightRecord
import com.devansh.pulse.engine.Calories
import com.devansh.pulse.engine.DayEngine
import com.devansh.pulse.engine.DayMetrics
import com.devansh.pulse.engine.HrPoint
import com.devansh.pulse.engine.RawDay
import com.devansh.pulse.engine.SleepSessionIn
import com.devansh.pulse.engine.SleepStage
import com.devansh.pulse.engine.StageSeg
import com.devansh.pulse.engine.Stress
import com.devansh.pulse.engine.StressPoint
import com.devansh.pulse.engine.UserProfile
import com.devansh.pulse.engine.WorkoutIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Live, un-cached detail for the day on screen (charts need raw samples). */
data class DayDetail(
    val date: LocalDate,
    val hr: List<HrPoint>,
    val stress: List<StressPoint>,
    val restingHr: Int,
    val maxHr: Int,
)

class HealthRepository(
    private val hc: HealthConnectManager,
    private val metrics: MetricsStore,
    private val profileStore: ProfileStore,
) {
    private val refreshLock = Mutex()
    private val zone: ZoneId get() = ZoneId.systemDefault()

    // ------------------------------------------------------------------ raw read for one day

    suspend fun readRawDay(date: LocalDate, now: Instant = Instant.now()): RawDay {
        val z = zone
        val start = date.atStartOfDay(z).toInstant()
        val end = date.plusDays(1).atStartOfDay(z).toInstant()
        val until = minOf(end, now)
        val nightStart = start.minus(Duration.ofHours(12))

        val agg = hc.aggregate(
            setOf(
                StepsRecord.COUNT_TOTAL, DistanceRecord.DISTANCE_TOTAL, FloorsClimbedRecord.FLOORS_CLIMBED_TOTAL,
                TotalCaloriesBurnedRecord.ENERGY_TOTAL, ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL,
                NutritionRecord.ENERGY_TOTAL, HydrationRecord.VOLUME_TOTAL,
            ),
            start, until,
        )

        val hourly = hc.aggregateBuckets(setOf(TotalCaloriesBurnedRecord.ENERGY_TOTAL), start, until, Duration.ofHours(1))
        val hourlyBuckets: List<Calories.HourBucket?> = (0 until 24).map { h ->
            val hs = start.plus(Duration.ofHours(h.toLong()))
            val g = hourly.firstOrNull { !it.startTime.isBefore(hs) && it.startTime.isBefore(hs.plus(Duration.ofHours(1))) }
            g?.result?.get(TotalCaloriesBurnedRecord.ENERGY_TOTAL)?.let { e ->
                val effEnd = minOf(g.endTime, now)
                val frac = Duration.between(g.startTime, effEnd).toMillis() / 3_600_000.0
                Calories.HourBucket(e.inKilocalories, frac)
            }
        }

        val steps5 = hc.aggregateBuckets(setOf(StepsRecord.COUNT_TOTAL), start, until, Duration.ofMinutes(5))
            .associate { it.startTime.toEpochMilli() to (it.result[StepsRecord.COUNT_TOTAL] ?: 0L) }

        val hr = hc.readSafe(HeartRateRecord::class, nightStart, until)
            .flatMap { r -> r.samples.map { HrPoint(it.time.toEpochMilli(), it.beatsPerMinute.toInt()) } }
            .filter { it.bpm in 25..230 }
            .distinctBy { it.t }
            .sortedBy { it.t }

        val sleep = hc.readSafe(SleepSessionRecord::class, nightStart, start.plus(Duration.ofHours(18))).map { s ->
            SleepSessionIn(
                s.startTime.toEpochMilli(), s.endTime.toEpochMilli(),
                s.stages.mapNotNull { st ->
                    val stage = when (st.stage) {
                        SleepSessionRecord.STAGE_TYPE_AWAKE, SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED,
                        SleepSessionRecord.STAGE_TYPE_OUT_OF_BED -> SleepStage.AWAKE
                        SleepSessionRecord.STAGE_TYPE_LIGHT -> SleepStage.LIGHT
                        SleepSessionRecord.STAGE_TYPE_DEEP -> SleepStage.DEEP
                        SleepSessionRecord.STAGE_TYPE_REM -> SleepStage.REM
                        SleepSessionRecord.STAGE_TYPE_SLEEPING -> SleepStage.ASLEEP
                        else -> null
                    }
                    stage?.let { StageSeg(st.startTime.toEpochMilli(), st.endTime.toEpochMilli(), it) }
                },
            )
        }

        val workouts = hc.readSafe(ExerciseSessionRecord::class, start, until).map { w ->
            val kcal = hc.aggregate(setOf(TotalCaloriesBurnedRecord.ENERGY_TOTAL), w.startTime, w.endTime)
                ?.get(TotalCaloriesBurnedRecord.ENERGY_TOTAL)?.inKilocalories
            WorkoutIn(
                id = w.metadata.id, title = w.title ?: exerciseName(w.exerciseType), exerciseType = w.exerciseType,
                start = w.startTime.toEpochMilli(), end = w.endTime.toEpochMilli(), deviceTotalKcal = kcal,
            )
        }

        val rhr = hc.readSafe(RestingHeartRateRecord::class, start, end).maxByOrNull { it.time }?.beatsPerMinute?.toInt()
        val hrv = hc.readSafe(HeartRateVariabilityRmssdRecord::class, nightStart, until)
            .map { it.time.toEpochMilli() to it.heartRateVariabilityMillis }.filter { it.second in 3.0..300.0 }
        val resp = hc.readSafe(RespiratoryRateRecord::class, nightStart, until)
            .map { it.time.toEpochMilli() to it.rate }.filter { it.second in 4.0..40.0 }
        val spo2 = hc.readSafe(OxygenSaturationRecord::class, nightStart, until).map { it.percentage.value }
            .filter { it in 70.0..100.0 }.takeIf { it.isNotEmpty() }?.average()
        val vo2 = hc.readSafe(Vo2MaxRecord::class, start.minus(Duration.ofDays(14)), end).maxByOrNull { it.time }?.vo2MillilitersPerMinuteKilogram
        val weight = hc.readSafe(WeightRecord::class, start.minus(Duration.ofDays(60)), end).maxByOrNull { it.time }?.weight?.inKilograms
        val bodyFat = hc.readSafe(BodyFatRecord::class, start.minus(Duration.ofDays(60)), end).maxByOrNull { it.time }?.percentage?.value
        val bmr = hc.readSafe(BasalMetabolicRateRecord::class, start.minus(Duration.ofDays(30)), end)
            .maxByOrNull { it.time }?.basalMetabolicRate?.inKilocaloriesPerDay
        val skin = if (hc.skinTempSupported) hc.readSafe(SkinTemperatureRecord::class, nightStart, until)
            .flatMap { r -> r.deltas.map { it.delta.inCelsius } }.takeIf { it.isNotEmpty() }?.average() else null

        val offsetMin = z.rules.getOffset(start).totalSeconds / 60
        return RawDay(
            date = date.toString(), dayStart = start.toEpochMilli(), dayEnd = end.toEpochMilli(), now = now.toEpochMilli(),
            zoneOffsetMin = offsetMin, currentYear = date.year,
            steps = agg?.get(StepsRecord.COUNT_TOTAL) ?: 0L,
            distanceKm = agg?.get(DistanceRecord.DISTANCE_TOTAL)?.inKilometers ?: 0.0,
            floors = agg?.get(FloorsClimbedRecord.FLOORS_CLIMBED_TOTAL) ?: 0.0,
            totalKcal = agg?.get(TotalCaloriesBurnedRecord.ENERGY_TOTAL)?.inKilocalories,
            hourlyTotal = hourlyBuckets,
            deviceActiveKcal = agg?.get(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)?.inKilocalories?.takeIf { it > 0 },
            bmrRecordPerDay = bmr,
            hr = hr, restingHrRecord = rhr, hrv = hrv, resp = resp, spo2 = spo2, skinTempDelta = skin,
            vo2max = vo2, weightKg = weight, bodyFatPct = bodyFat,
            kcalIn = agg?.get(NutritionRecord.ENERGY_TOTAL)?.inKilocalories?.takeIf { it > 0 },
            hydrationL = agg?.get(HydrationRecord.VOLUME_TOTAL)?.inLiters?.takeIf { it > 0 },
            sleepSessions = sleep, workouts = workouts, stepsPer5Min = steps5,
        )
    }

    // ------------------------------------------------------------------ compute & cache

    private suspend fun computeDay(date: LocalDate, profile: UserProfile, now: Instant): Pair<DayMetrics, RawDay> {
        val raw = readRawDay(date, now)
        val history = metrics.days.value.values.toList()
        return DayEngine.compute(raw, profile, history) to raw
    }

    /**
     * Recompute today and yesterday, and backfill any missing days (oldest first, so baselines build correctly).
     * [onProgress] receives (done, total) for the first-run backfill.
     */
    suspend fun refresh(backfillDays: Int = 30, onProgress: (Int, Int) -> Unit = { _, _ -> }) = refreshLock.withLock {
        metrics.ensureLoaded()
        val profile = profileStore.profile.value
        val now = Instant.now()
        val today = LocalDate.now(zone)
        val existing = metrics.days.value
        val todo = (backfillDays downTo 0).map { today.minusDays(it.toLong()) }.filter { d ->
            val m = existing[d.toString()]
            m == null || !m.complete || d >= today.minusDays(1)
        }
        todo.forEachIndexed { i, d ->
            val (m, _) = computeDay(d, profile, now)
            metrics.put(listOf(m))
            onProgress(i + 1, todo.size)
        }
    }

    /** Re-run the engine over every cached day after a profile change (age, sex, weight, max HR…). */
    suspend fun recomputeAll(days: Int = 60, onProgress: (Int, Int) -> Unit = { _, _ -> }) = refreshLock.withLock {
        metrics.clear()
        val profile = profileStore.profile.value
        val now = Instant.now()
        val today = LocalDate.now(zone)
        val list = (days downTo 0).map { today.minusDays(it.toLong()) }
        list.forEachIndexed { i, d ->
            val (m, _) = computeDay(d, profile, now)
            metrics.put(listOf(m))
            onProgress(i + 1, list.size)
        }
    }

    suspend fun detail(date: LocalDate): DayDetail {
        val profile = profileStore.profile.value
        val raw = readRawDay(date)
        val history = metrics.days.value.values.filter { it.date < raw.date }.sortedBy { it.date }
        val cached = metrics.days.value[raw.date]
        val ctx = DayEngine.context(raw, profile, history, cached?.restingHr)
        val excluded = raw.sleepSessions.map { it.start..it.end } + raw.workouts.map { it.start..it.end }
        val stress = Stress.timeline(raw.hr, raw.dayStart, minOf(raw.now, raw.dayEnd), ctx.restingHr, ctx.maxHr, raw.stepsPer5Min, excluded)
        return DayDetail(date, raw.hr, stress, ctx.restingHr, ctx.maxHr)
    }
}

fun exerciseName(type: Int): String = when (type) {
    ExerciseSessionRecord.EXERCISE_TYPE_RUNNING -> "Run"
    ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> "Treadmill run"
    ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "Walk"
    ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> "Hike"
    ExerciseSessionRecord.EXERCISE_TYPE_BIKING -> "Ride"
    ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> "Indoor ride"
    ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL -> "Pool swim"
    ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> "Open-water swim"
    ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING -> "Strength training"
    ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> "Weightlifting"
    ExerciseSessionRecord.EXERCISE_TYPE_CALISTHENICS -> "Calisthenics"
    ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING -> "HIIT"
    ExerciseSessionRecord.EXERCISE_TYPE_YOGA -> "Yoga"
    ExerciseSessionRecord.EXERCISE_TYPE_PILATES -> "Pilates"
    ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL -> "Elliptical"
    ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE -> "Rowing"
    ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING -> "Stair climbing"
    ExerciseSessionRecord.EXERCISE_TYPE_BADMINTON -> "Badminton"
    ExerciseSessionRecord.EXERCISE_TYPE_TENNIS -> "Tennis"
    ExerciseSessionRecord.EXERCISE_TYPE_CRICKET -> "Cricket"
    ExerciseSessionRecord.EXERCISE_TYPE_SOCCER -> "Football"
    ExerciseSessionRecord.EXERCISE_TYPE_BASKETBALL -> "Basketball"
    ExerciseSessionRecord.EXERCISE_TYPE_DANCING -> "Dance"
    ExerciseSessionRecord.EXERCISE_TYPE_MARTIAL_ARTS -> "Martial arts"
    ExerciseSessionRecord.EXERCISE_TYPE_STRETCHING -> "Stretching"
    else -> "Workout"
}
