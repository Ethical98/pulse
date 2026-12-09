package com.devansh.pulse.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.aggregate.AggregationResult
import androidx.health.connect.client.aggregate.AggregationResultGroupedByDuration
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.BasalMetabolicRateRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.FloorsClimbedRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.HeightRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RespiratoryRateRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SkinTemperatureRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.Vo2MaxRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateGroupByDurationRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Duration
import java.time.Instant
import kotlin.coroutines.cancellation.CancellationException
import kotlin.reflect.KClass

/**
 * Thin wrapper around Health Connect. On a Pixel, the Google Health (Fitbit) app writes your Fitbit Air /
 * Pixel Watch data into Health Connect, and this app reads it on-device — nothing leaves the phone.
 */
class HealthConnectManager(private val context: Context) {

    companion object {
        const val PROVIDER = "com.google.android.apps.healthdata"
        const val PERMISSION_HISTORY = "android.permission.health.READ_HEALTH_DATA_HISTORY"
        const val PERMISSION_BACKGROUND = "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND"

        val CORE_TYPES: List<KClass<out Record>> = listOf(
            StepsRecord::class, DistanceRecord::class, FloorsClimbedRecord::class,
            TotalCaloriesBurnedRecord::class, ActiveCaloriesBurnedRecord::class, BasalMetabolicRateRecord::class,
            HeartRateRecord::class, RestingHeartRateRecord::class, HeartRateVariabilityRmssdRecord::class,
            RespiratoryRateRecord::class, OxygenSaturationRecord::class, Vo2MaxRecord::class,
            SleepSessionRecord::class, ExerciseSessionRecord::class,
            WeightRecord::class, HeightRecord::class, BodyFatRecord::class,
            HydrationRecord::class, NutritionRecord::class,
        )
    }

    fun sdkStatus(): Int = HealthConnectClient.getSdkStatus(context, PROVIDER)
    val isAvailable: Boolean get() = sdkStatus() == HealthConnectClient.SDK_AVAILABLE

    val client: HealthConnectClient by lazy { HealthConnectClient.getOrCreate(context) }

    private fun featureAvailable(feature: Int): Boolean = try {
        client.features.getFeatureStatus(feature) == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
    } catch (_: Throwable) { false }

    val skinTempSupported get() = featureAvailable(HealthConnectFeatures.FEATURE_SKIN_TEMPERATURE)
    val historySupported get() = featureAvailable(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_HISTORY)
    val backgroundSupported get() = featureAvailable(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND)

    fun requiredPermissions(): Set<String> = CORE_TYPES.map { HealthPermission.getReadPermission(it) }.toSet()

    fun allRequestedPermissions(): Set<String> = buildSet {
        addAll(requiredPermissions())
        if (skinTempSupported) add(HealthPermission.getReadPermission(SkinTemperatureRecord::class))
        if (historySupported) add(PERMISSION_HISTORY)
        if (backgroundSupported) add(PERMISSION_BACKGROUND)
    }

    suspend fun granted(): Set<String> = safe(emptySet()) { client.permissionController.getGrantedPermissions() }

    /** Minimum to be useful: heart rate, sleep and calories. */
    suspend fun hasEssentials(): Boolean {
        val g = granted()
        return listOf(HeartRateRecord::class, SleepSessionRecord::class, TotalCaloriesBurnedRecord::class)
            .all { HealthPermission.getReadPermission(it) in g }
    }

    fun playStoreIntent(): Intent = Intent(Intent.ACTION_VIEW).apply {
        setPackage("com.android.vending")
        data = Uri.parse("market://details?id=$PROVIDER&url=healthconnect%3A%2F%2Fonboarding")
        putExtra("overlay", true)
        putExtra("callerId", context.packageName)
    }

    // ------------------------------------------------------------------ reads

    suspend fun <T : Record> readAll(type: KClass<T>, start: Instant, end: Instant): List<T> {
        if (!end.isAfter(start)) return emptyList()
        val out = ArrayList<T>()
        var token: String? = null
        do {
            val resp = client.readRecords(
                ReadRecordsRequest(
                    recordType = type,
                    timeRangeFilter = TimeRangeFilter.between(start, end),
                    pageSize = 5000,
                    pageToken = token,
                )
            )
            out += resp.records
            token = resp.pageToken
        } while (!token.isNullOrEmpty())
        return out
    }

    /** Safe read: missing permission / unsupported type → empty list instead of a crash. */
    suspend fun <T : Record> readSafe(type: KClass<T>, start: Instant, end: Instant): List<T> =
        safe(emptyList()) { readAll(type, start, end) }

    suspend fun aggregate(metrics: Set<AggregateMetric<*>>, start: Instant, end: Instant): AggregationResult? = safe(null) {
        if (!end.isAfter(start)) null
        else client.aggregate(AggregateRequest(metrics = metrics, timeRangeFilter = TimeRangeFilter.between(start, end)))
    }

    suspend fun aggregateBuckets(
        metrics: Set<AggregateMetric<*>>, start: Instant, end: Instant, slice: Duration,
    ): List<AggregationResultGroupedByDuration> = safe(emptyList()) {
        if (!end.isAfter(start)) emptyList()
        else client.aggregateGroupByDuration(
            AggregateGroupByDurationRequest(metrics = metrics, timeRangeFilter = TimeRangeFilter.between(start, end), timeRangeSlicer = slice)
        )
    }

    private inline fun <R> safe(fallback: R, block: () -> R): R = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        android.util.Log.w("Pulse", "Health Connect call failed: ${e.message}")
        fallback
    }
}
