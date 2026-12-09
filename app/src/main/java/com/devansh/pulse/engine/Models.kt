package com.devansh.pulse.engine

import kotlinx.serialization.Serializable

/** Plain-Kotlin inputs/outputs for the analytics engine (no Android types, so it is unit-testable). */

enum class Sex { MALE, FEMALE }

@Serializable
data class UserProfile(
    val sex: Sex = Sex.MALE,
    val birthYear: Int = 1996,
    val heightCm: Double = 175.0,
    /** Fallback weight; the latest Health Connect weight overrides it. */
    val weightKg: Double = 72.0,
    /** Leave null to estimate (Tanaka 208 − 0.7·age, raised by any higher observed peak). */
    val maxHrOverride: Int? = null,
    /** Baseline nightly sleep need before strain / debt adjustments. */
    val baseSleepNeedHours: Double = 7.5,
    /** Target wake time used by the sleep coach, minutes after midnight. */
    val wakeMinutes: Int = 7 * 60,
    val stepGoal: Int = 10_000,
    val activeKcalGoal: Int = 600,
    val notifyRecovery: Boolean = true,
    val notifyBedtime: Boolean = true,
    val notifyStress: Boolean = false,
) {
    fun age(currentYear: Int): Int = (currentYear - birthYear).coerceIn(10, 100)
}

/** One heart-rate reading. [t] = epoch millis. */
data class HrPoint(val t: Long, val bpm: Int)

enum class SleepStage { AWAKE, LIGHT, DEEP, REM, ASLEEP }

data class StageSeg(val start: Long, val end: Long, val stage: SleepStage)

data class SleepSessionIn(
    val start: Long,
    val end: Long,
    val stages: List<StageSeg>,
)

data class WorkoutIn(
    val id: String,
    val title: String,
    val exerciseType: Int,
    val start: Long,
    val end: Long,
    /** Total calories recorded by the device inside the workout window (may be null). */
    val deviceTotalKcal: Double?,
)

// ---------- Cached / computed per-day results ----------

@Serializable
data class SleepSummary(
    val start: Long,
    val end: Long,
    val inBedMin: Int,
    val asleepMin: Int,
    val awakeMin: Int,
    val lightMin: Int,
    val deepMin: Int,
    val remMin: Int,
    val hasStages: Boolean,
    val efficiency: Double,          // 0..1
    val needMin: Int,
    val performance: Int,            // 0..100
    val consistency: Int?,           // 0..100
    val debtMin: Int,
    val napMin: Int,
    val disturbances: Int,
    val lowestHr: Int?,
    val avgHr: Int?,
)

@Serializable
data class WorkoutSummary(
    val id: String,
    val title: String,
    val exerciseType: Int,
    val start: Long,
    val end: Long,
    val strain: Double,
    val activeKcal: Double,
    val activeKcalSource: String,
    val avgHr: Int?,
    val maxHr: Int?,
    val zoneMinutes: List<Double>,   // Z1..Z5
)

@Serializable
data class RecoveryParts(
    val hrvZ: Double?,
    val rhrZ: Double?,
    val sleepZ: Double?,
    val respZ: Double?,
    val tempPenalty: Double,
    val calibrating: Boolean,
)

@Serializable
data class DayMetrics(
    val date: String,                // ISO yyyy-MM-dd
    val computedAt: Long,
    val complete: Boolean,           // false for "today"
    // Activity
    val steps: Long = 0,
    val distanceKm: Double = 0.0,
    val floors: Double = 0.0,
    // Energy
    val totalKcal: Double = 0.0,
    val bmrKcal: Double = 0.0,
    val bmrSource: String = "",
    val activeKcal: Double = 0.0,
    val activeKcalSource: String = "",
    val deviceActiveKcal: Double? = null,
    val hrActiveKcal: Double? = null,
    val hourlyActiveKcal: List<Double> = emptyList(),
    val kcalIn: Double? = null,
    val hydrationL: Double? = null,
    // Heart
    val restingHr: Int? = null,
    val restingHrSource: String = "",
    val hrvMs: Double? = null,
    val respRate: Double? = null,
    val spo2: Double? = null,
    val skinTempDeltaC: Double? = null,
    val vo2max: Double? = null,
    val weightKg: Double? = null,
    val bodyFatPct: Double? = null,
    val avgHr: Int? = null,
    val maxHrSeen: Int? = null,
    // Whoop-style
    val strain: Double? = null,
    val trimp: Double = 0.0,
    val zoneMinutes: List<Double> = List(5) { 0.0 },
    val recovery: Int? = null,
    val recoveryParts: RecoveryParts? = null,
    val sleep: SleepSummary? = null,
    val workouts: List<WorkoutSummary> = emptyList(),
    val avgStress: Double? = null,
    val highStressMin: Int = 0,
    val hrSampleCount: Int = 0,
)

/** 5-minute stress window for the stress monitor. */
data class StressPoint(val t: Long, val level: Double?)
