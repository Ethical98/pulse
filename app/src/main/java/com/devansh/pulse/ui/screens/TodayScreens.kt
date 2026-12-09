package com.devansh.pulse.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.devansh.pulse.MainViewModel
import com.devansh.pulse.data.DayDetail
import com.devansh.pulse.engine.DayMetrics
import com.devansh.pulse.engine.HrPoint
import com.devansh.pulse.engine.Recovery
import com.devansh.pulse.engine.Sleep
import com.devansh.pulse.engine.Strain
import com.devansh.pulse.engine.Stress
import com.devansh.pulse.engine.WorkoutSummary
import com.devansh.pulse.ui.components.Bars
import com.devansh.pulse.ui.components.BigNumber
import com.devansh.pulse.ui.components.Card
import com.devansh.pulse.ui.components.DateBar
import com.devansh.pulse.ui.components.EmptyNote
import com.devansh.pulse.ui.components.KeyValue
import com.devansh.pulse.ui.components.Legend
import com.devansh.pulse.ui.components.Ring
import com.devansh.pulse.ui.components.SectionTitle
import com.devansh.pulse.ui.components.Stat
import com.devansh.pulse.ui.components.StatRow
import com.devansh.pulse.ui.components.fmt0
import com.devansh.pulse.ui.components.fmt1
import com.devansh.pulse.ui.theme.PulseColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun ScreenColumn(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) { content(); Spacer(Modifier.height(24.dp)) }
}

@Composable
fun DayHeader(vm: MainViewModel) {
    val date by vm.selectedDate.collectAsState()
    val syncing by vm.syncing.collectAsState()
    val progress by vm.progress.collectAsState()
    val error by vm.error.collectAsState()
    DateBar(date, vm::select, syncing)
    progress?.let { (d, t) -> Text("Building your baseline… $d / $t days", color = PulseColors.Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp)) }
    error?.let { Text(it, color = PulseColors.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp)) }
}

// ============================================================ TODAY

@Composable
fun TodayScreen(vm: MainViewModel, open: (String) -> Unit) {
    val day by vm.selectedDay.collectAsState()
    val profile by vm.profile.collectAsState()
    Column {
        DayHeader(vm)
        ScreenColumn {
            val d = day
            if (d == null) { Card { EmptyNote("No data for this day yet. Pull data by keeping the Google Health app synced, then tap refresh in More → Settings.") }; return@ScreenColumn }

            // Three dials, Whoop-style
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Dial("Recovery", d.recovery?.let { "$it%" } ?: "—", (d.recovery ?: 0) / 100f, PulseColors.recovery(d.recovery)) { open("recovery") }
                Dial("Strain", d.strain?.let { "%.1f".format(it) } ?: "—", ((d.strain ?: 0.0) / 21.0).toFloat(), PulseColors.Strain) { open("strain") }
                Dial("Sleep", d.sleep?.let { "${it.performance}%" } ?: "—", (d.sleep?.performance ?: 0) / 100f, PulseColors.Sleep) { open("sleep") }
            }

            Card(Modifier.clickable { open("recovery") }) {
                SectionTitle("Today's guidance")
                val target = Strain.targetFor(d.recovery)
                Text(Recovery.advice(d.recovery), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                KeyValue("Optimal strain", "%.0f – %.0f".format(target.start, target.endInclusive), PulseColors.Strain)
                d.strain?.let { s ->
                    val status = when {
                        s < target.start -> "Room for %.1f more".format(target.start - s)
                        s <= target.endInclusive -> "In the optimal zone"
                        else -> "Over target — prioritise rest"
                    }
                    KeyValue("Status", status)
                }
            }

            Card(Modifier.clickable { open("calories") }) {
                SectionTitle("Active calories", trailing = d.activeKcalSource)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ring((d.activeKcal / profile.activeKcalGoal).toFloat(), PulseColors.Calories, 92.dp, 10.dp) {
                        Text("${(d.activeKcal / profile.activeKcalGoal * 100).toInt()}%", fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.padding(8.dp))
                    Column {
                        BigNumber(fmt0(d.activeKcal), "kcal", PulseColors.Calories)
                        Text("of ${profile.activeKcalGoal} goal · ${fmt0(d.totalKcal)} total", color = PulseColors.Muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            Card {
                SectionTitle("Activity")
                StatRow {
                    Stat("Steps", "%,d".format(d.steps), Modifier.weight(1f), sub = "goal ${"%,d".format(profile.stepGoal)}", color = PulseColors.Steps)
                    Stat("Distance", "%.2f km".format(d.distanceKm), Modifier.weight(1f))
                    Stat("Floors", fmt0(d.floors), Modifier.weight(1f))
                }
            }

            Card(Modifier.clickable { open("recovery") }) {
                SectionTitle("Vitals")
                StatRow {
                    Stat("RHR", d.restingHr?.let { "$it" } ?: "—", Modifier.weight(1f), sub = "bpm")
                    Stat("HRV", fmt0(d.hrvMs), Modifier.weight(1f), sub = "ms")
                    Stat("Resp.", fmt1(d.respRate), Modifier.weight(1f), sub = "rpm")
                }
                StatRow {
                    Stat("SpO₂", d.spo2?.let { "%.0f%%".format(it) } ?: "—", Modifier.weight(1f))
                    Stat("Skin temp", d.skinTempDeltaC?.let { "%+.1f°".format(it) } ?: "—", Modifier.weight(1f), sub = "vs baseline")
                    Stat("VO₂ max", fmt1(d.vo2max), Modifier.weight(1f))
                }
            }

            Card(Modifier.clickable { open("stress") }) {
                SectionTitle("Stress monitor")
                StatRow {
                    Stat("Average", d.avgStress?.let { "%.1f".format(it) } ?: "—", Modifier.weight(1f), sub = Stress.label(d.avgStress), color = PulseColors.Stress)
                    Stat("High stress", "${d.highStressMin} min", Modifier.weight(1f))
                }
            }

            if (d.workouts.isNotEmpty()) Card(Modifier.clickable { open("strain") }) {
                SectionTitle("Workouts")
                d.workouts.forEach { WorkoutRow(it) }
            }
        }
    }
}

@Composable
private fun Dial(label: String, value: String, progress: Float, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onClick)) {
        Ring(progress, color, 104.dp, 9.dp) { Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = color) }
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = PulseColors.Muted)
    }
}

private val timeFmt = DateTimeFormatter.ofPattern("h:mm a")
fun clock(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(timeFmt)

@Composable
fun WorkoutRow(w: WorkoutSummary) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(w.title, style = MaterialTheme.typography.titleMedium)
                Text("${clock(w.start)} – ${clock(w.end)} · ${(w.end - w.start) / 60_000} min", color = PulseColors.Muted, style = MaterialTheme.typography.bodySmall)
            }
            Text("%.1f".format(w.strain), color = PulseColors.Strain, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        }
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("${fmt0(w.activeKcal)} active kcal", color = PulseColors.Calories, style = MaterialTheme.typography.bodySmall)
            w.avgHr?.let { Text("avg $it bpm", color = PulseColors.Muted, style = MaterialTheme.typography.bodySmall) }
            w.maxHr?.let { Text("max $it", color = PulseColors.Muted, style = MaterialTheme.typography.bodySmall) }
        }
        if (w.zoneMinutes.sum() > 0) {
            Spacer(Modifier.height(6.dp))
            com.devansh.pulse.ui.components.StackedBar(w.zoneMinutes.mapIndexed { i, m -> m to PulseColors.Zones[i] }, height = 8.dp)
        }
    }
}

// ============================================================ CALORIES

@Composable
fun CaloriesScreen(vm: MainViewModel) {
    val day by vm.selectedDay.collectAsState()
    val all by vm.sortedDays.collectAsState()
    val profile by vm.profile.collectAsState()
    Column {
        DayHeader(vm)
        ScreenColumn {
            val d = day ?: run { Card { EmptyNote("No calorie data for this day.") }; return@ScreenColumn }
            Card {
                SectionTitle("Active energy")
                BigNumber(fmt0(d.activeKcal), "kcal", PulseColors.Calories, 44)
                Text("Method: ${d.activeKcalSource}", color = PulseColors.Muted, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(12.dp))
                StatRow {
                    Stat("Total", fmt0(d.totalKcal), Modifier.weight(1f), sub = "Google Health")
                    Stat("Resting (BMR)", fmt0(d.bmrKcal), Modifier.weight(1f), sub = d.bmrSource)
                }
            }

            Card {
                SectionTitle("By hour")
                if (d.hourlyActiveKcal.isEmpty()) EmptyNote("Hourly totals aren't available for this day.")
                else Bars(
                    d.hourlyActiveKcal.map { it }, PulseColors.Calories, height = 130.dp,
                    labels = (0 until 24).map { if (it % 6 == 0) "${if (it == 0) 12 else if (it > 12) it - 12 else it}${if (it < 12) "a" else "p"}" else "" },
                )
                val peak = d.hourlyActiveKcal.withIndex().maxByOrNull { it.value }
                if (peak != null && peak.value > 0) Text(
                    "Most active hour: ${peak.index}:00 · ${fmt0(peak.value)} kcal",
                    color = PulseColors.Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp),
                )
            }

            Card {
                val last = all.takeLast(14)
                SectionTitle("Last 14 days", trailing = "avg ${fmt0(last.map { it.activeKcal }.average().takeIf { !it.isNaN() })}")
                Bars(
                    last.map { it.activeKcal }, PulseColors.Calories, height = 120.dp, goal = profile.activeKcalGoal.toDouble(),
                    labels = last.map { LocalDate.parse(it.date).dayOfMonth.toString() }, highlightLast = true,
                )
            }

            Card {
                SectionTitle("Cross-checks")
                KeyValue("Device-reported active", d.deviceActiveKcal?.let { "${fmt0(it)} kcal" } ?: "not provided")
                KeyValue("Heart-rate estimate (workouts)", d.hrActiveKcal?.let { "${fmt0(it)} kcal" } ?: "—")
                KeyValue("Workouts (logged)", "${fmt0(d.workouts.sumOf { it.activeKcal })} kcal")
                KeyValue("Non-exercise activity", "${fmt0((d.activeKcal - d.workouts.sumOf { it.activeKcal }).coerceAtLeast(0.0))} kcal")
            }

            Card {
                SectionTitle("Energy balance")
                KeyValue("Calories in (logged)", d.kcalIn?.let { "${fmt0(it)} kcal" } ?: "not logged")
                KeyValue("Calories out (total)", "${fmt0(d.totalKcal)} kcal")
                d.kcalIn?.let {
                    val bal = it - d.totalKcal
                    KeyValue("Balance", "%+,.0f kcal".format(bal), if (bal > 0) PulseColors.Yellow else PulseColors.Green)
                }
                KeyValue("Hydration", d.hydrationL?.let { "%.1f L".format(it) } ?: "not logged")
            }

            Card {
                SectionTitle("How this is calculated")
                Text(
                    "Google Health reports total calories, which already include your basal metabolic rate (BMR). " +
                        "Pulse removes BMR hour by hour — active = max(0, hourly total − BMR ÷ 24) — the same definition Apple Health and Garmin use for active energy. " +
                        "BMR comes from Google Health when it's shared, otherwise from the Mifflin–St Jeor equation using your profile. " +
                        "Workout calories use the device's total for that window minus BMR, or a heart-rate model (Keytel 2005) if no device total exists.",
                    style = MaterialTheme.typography.bodySmall, color = PulseColors.Muted,
                )
            }
        }
    }
}

// ============================================================ shared HR chart

@Composable
fun HeartRateChart(detail: DayDetail?, day: DayMetrics?) {
    val hr = detail?.hr ?: emptyList()
    if (hr.isEmpty() || day == null) { EmptyNote("No heart-rate samples for this day."); return }
    val dayStart = LocalDate.parse(day.date).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val dayEnd = dayStart + 86_400_000L
    val pts: List<HrPoint> = hr.filter { it.t in dayStart until dayEnd }
    if (pts.isEmpty()) { EmptyNote("No heart-rate samples for this day."); return }
    val lo = (pts.minOf { it.bpm } - 5).toFloat()
    val hi = (pts.maxOf { it.bpm } + 5).toFloat()
    val reserve = (detail!!.maxHr - detail.restingHr).toFloat()
    Canvas(Modifier.fillMaxWidth().height(150.dp)) {
        fun x(t: Long) = ((t - dayStart).toFloat() / (dayEnd - dayStart)) * size.width
        fun y(b: Int) = size.height - (b - lo) / (hi - lo) * size.height
        for (i in 0 until pts.size - 1) {
            val a = pts[i]; val b = pts[i + 1]
            if (b.t - a.t > 10 * 60_000L) continue
            val z = Strain.zoneIndex(((a.bpm - detail.restingHr) / reserve).toDouble())
            val c = if (z < 0) PulseColors.Muted else PulseColors.Zones[z]
            drawLine(c, Offset(x(a.t), y(a.bpm)), Offset(x(b.t), y(b.bpm)), 3f)
        }
        for (h in listOf(6, 12, 18)) {
            val xx = size.width * h / 24f
            drawLine(PulseColors.Line, Offset(xx, 0f), Offset(xx, size.height), 1f)
        }
        drawRect(PulseColors.Line, style = Stroke(1f))
    }
    Row(Modifier.fillMaxWidth()) {
        listOf("12a", "6a", "12p", "6p", "").forEach { Text(it, Modifier.weight(1f), color = PulseColors.Muted, fontSize = 9.sp) }
    }
    Legend(listOf("Rest" to PulseColors.Muted) + (1..5).map { "Z$it" to PulseColors.Zones[it - 1] })
}

fun sleepClock(ms: Long) = clock(ms)
fun dur(min: Int) = Sleep.fmtDur(min)
