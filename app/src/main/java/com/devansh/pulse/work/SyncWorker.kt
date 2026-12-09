package com.devansh.pulse.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.devansh.pulse.MainActivity
import com.devansh.pulse.PulseApp
import com.devansh.pulse.R
import com.devansh.pulse.engine.Recovery
import com.devansh.pulse.engine.Sleep
import com.devansh.pulse.engine.Strain
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * Hourly background refresh (needs the Health Connect "read in background" permission).
 * Posts: morning recovery, bedtime reminder from the sleep coach, and optional high-stress nudges.
 */
class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as PulseApp
        val c = app.container
        if (!c.hc.isAvailable || !c.hc.hasEssentials()) return Result.success()
        if (HcPermissions.BACKGROUND !in c.hc.granted()) return Result.success()
        try {
            c.repo.refresh(backfillDays = 2)
        } catch (e: Exception) {
            return Result.retry()
        }
        val profile = c.profiles.profile.value
        val today = LocalDate.now()
        val m = c.metrics.days.value[today.toString()] ?: return Result.success()
        val now = LocalTime.now()

        // Morning recovery
        if (profile.notifyRecovery && m.recovery != null && c.profiles.flag("rec") != today.toString()) {
            val target = Strain.targetFor(m.recovery)
            Notifier.post(
                applicationContext, 1, "Recovery ${m.recovery}% · ${Recovery.zone(m.recovery)}",
                "Strain target ${target.start.toInt()}–${target.endInclusive.toInt()}. ${Recovery.advice(m.recovery)}",
            )
            c.profiles.setFlag("rec", today.toString())
        }

        // Bedtime reminder (≈ 30 min before the "Peak" bedtime)
        if (profile.notifyBedtime && c.profiles.flag("bed") != today.toString()) {
            val need = Sleep.needMinutes(profile.baseSleepNeedHours, m.strain, m.sleep?.debtMin ?: 0, 0)
            val eff = c.metrics.days.value.values.mapNotNull { it.sleep?.efficiency }.takeLast(14).average().takeIf { !it.isNaN() } ?: 0.9
            val bed = Sleep.coach(need, profile.wakeMinutes, eff).first().bedtimeMinutes
            val nowMin = now.hour * 60 + now.minute
            val diff = ((bed - nowMin) % 1440 + 1440) % 1440
            if (diff in 0..75) {
                Notifier.post(
                    applicationContext, 2, "Wind down — bed by ${Sleep.fmtClock(bed)}",
                    "You need ${Sleep.fmtDur(need)} of sleep tonight to wake at ${Sleep.fmtClock(profile.wakeMinutes)} at 100%.",
                )
                c.profiles.setFlag("bed", today.toString())
            }
        }

        // High stress
        if (profile.notifyStress) {
            val detail = c.repo.detail(today)
            val recent = detail.stress.takeLast(6).mapNotNull { it.level }
            val last = c.profiles.flag("stress")?.toLongOrNull() ?: 0L
            if (recent.size >= 4 && recent.average() >= 2.2 && System.currentTimeMillis() - last > 3 * 3_600_000L) {
                Notifier.post(applicationContext, 3, "Stress is running high", "Try 2 minutes of slow breathing: in for 4, out for 6.")
                c.profiles.setFlag("stress", System.currentTimeMillis().toString())
            }
        }
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            val req = PeriodicWorkRequestBuilder<SyncWorker>(1, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("pulse-sync", ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}

object HcPermissions {
    const val BACKGROUND = "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND"
}

object Notifier {
    private const val CHANNEL = "pulse"

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Pulse insights", NotificationManager.IMPORTANCE_DEFAULT))
    }

    @android.annotation.SuppressLint("MissingPermission")
    fun post(context: Context, id: Int, title: String, text: String) {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannel(context)
        val pi = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_pulse)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(id, n)
    }
}
