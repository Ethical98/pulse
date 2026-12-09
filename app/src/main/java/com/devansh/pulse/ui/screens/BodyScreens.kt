package com.devansh.pulse.ui.screens

import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.devansh.pulse.MainViewModel
import com.devansh.pulse.engine.Recovery
import com.devansh.pulse.engine.Sleep
import com.devansh.pulse.engine.Strain
import com.devansh.pulse.engine.Stress
import com.devansh.pulse.ui.components.Bars
import com.devansh.pulse.ui.components.BigNumber
import com.devansh.pulse.ui.components.Card
import com.devansh.pulse.ui.components.EmptyNote
import com.devansh.pulse.ui.components.KeyValue
import com.devansh.pulse.ui.components.Legend
import com.devansh.pulse.ui.components.Line
import com.devansh.pulse.ui.components.Ring
import com.devansh.pulse.ui.components.SectionTitle
import com.devansh.pulse.ui.components.StackedBar
import com.devansh.pulse.ui.components.Stat
import com.devansh.pulse.ui.components.StatRow
import com.devansh.pulse.ui.components.ZoneBars
import com.devansh.pulse.ui.components.fmt0
import com.devansh.pulse.ui.components.fmt1
import com.devansh.pulse.ui.theme.PulseColors
import kotlinx.coroutines.delay
import androidx.compose.runtime.LaunchedEffect
import java.time.LocalDate
import kotlin.math.ln
import kotlin.math.exp

// ============================================================ SLEEP

@Composable
fun SleepScreen(vm: MainViewModel) {
    val day by vm.selectedDay.collectAsState()
    val all by vm.sortedDays.collectAsState()
    val profile by vm.profile.collectAsState()
    Column {
        DayHeader(vm)
        ScreenColumn {
            val d = day
            val s = d?.sleep
            if (s == null) {
                Card { EmptyNote("No main sleep recorded that ended on this day. Wear your Fitbit Air overnight and make sure the Google Health app shares Sleep with Health Connect.") }
            } else {
                Card {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Ring(s.performance / 100f, PulseColors.Sleep, 120.dp, 11.dp) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${s.performance}%", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = PulseColors.Sleep)
                                Text("PERFORMANCE", style = MaterialTheme.typography.labelSmall, color = PulseColors.Muted)
                            }
                        }
                        Spacer(Modifier.size(16.dp))
                        Column {
                            BigNumber(dur(s.asleepMin).replace(" ", ""), null, sizeSp = 28)
                            Text("of ${dur(s.needMin)} needed", color = PulseColors.Muted, style = MaterialTheme.typography.bodySmall)
                            Text("${sleepClock(s.start)} → ${sleepClock(s.end)}", color = PulseColors.Muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                Card {
                    SectionTitle("Stages")
                    if (s.hasStages) {
                        StackedBar(listOf(
                            s.awakeMin.toDouble() to PulseColors.Awake, s.lightMin.toDouble() to PulseColors.Light,
                            s.deepMin.toDouble() to PulseColors.Deep, s.remMin.toDouble() to PulseColors.Rem,
                        ), height = 18.dp)
                        Legend(listOf("Awake" to PulseColors.Awake, "Light" to PulseColors.Light, "Deep" to PulseColors.Deep, "REM" to PulseColors.Rem))
                        Spacer(Modifier.height(8.dp))
                        fun pct(m: Int) = if (s.asleepMin > 0) " · ${m * 100 / s.asleepMin}%" else ""
                        KeyValue("Deep (SWS)", dur(s.deepMin) + pct(s.deepMin))
                        KeyValue("REM", dur(s.remMin) + pct(s.remMin))
                        KeyValue("Light", dur(s.lightMin) + pct(s.lightMin))
                        KeyValue("Awake", dur(s.awakeMin))
                        KeyValue("Restorative (deep + REM)", dur(s.deepMin + s.remMin), PulseColors.Sleep)
                    } else EmptyNote("Stage data wasn't shared for this night — only total time asleep.")
                }

                Card {
                    SectionTitle("Quality")
                    StatRow {
                        Stat("Efficiency", "%.0f%%".format(s.efficiency * 100), Modifier.weight(1f))
                        Stat("Consistency", s.consistency?.let { "$it%" } ?: "—", Modifier.weight(1f))
                        Stat("Disturbances", "${s.disturbances}", Modifier.weight(1f))
                    }
                    StatRow {
                        Stat("Sleep debt", dur(s.debtMin), Modifier.weight(1f), color = if (s.debtMin > 60) PulseColors.Yellow else PulseColors.Text)
                        Stat("Lowest HR", s.lowestHr?.let { "$it" } ?: "—", Modifier.weight(1f), sub = "bpm")
                        Stat("Avg HR", s.avgHr?.let { "$it" } ?: "—", Modifier.weight(1f), sub = "bpm")
                    }
                    if (s.napMin > 0) KeyValue("Naps", dur(s.napMin))
                    d?.respRate?.let { KeyValue("Respiratory rate", "%.1f rpm".format(it)) }
                    d?.spo2?.let { KeyValue("Blood oxygen", "%.0f%%".format(it)) }
                }
            }

            // Sleep coach for tonight
            val ref = all.lastOrNull()
            if (ref != null) {
                val need = Sleep.needMinutes(profile.baseSleepNeedHours, ref.strain, ref.sleep?.debtMin ?: 0, 0)
                val eff = all.takeLast(14).mapNotNull { it.sleep?.efficiency }.average().takeIf { !it.isNaN() } ?: 0.9
                Card {
                    SectionTitle("Sleep coach · tonight", trailing = "wake ${Sleep.fmtClock(profile.wakeMinutes)}")
                    Text("You need ${dur(need)} tonight (baseline + today's strain + recent debt).", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    Sleep.coach(need, profile.wakeMinutes, eff).forEach { o ->
                        KeyValue("${o.label} (${o.pct}%)", "in bed by ${Sleep.fmtClock(o.bedtimeMinutes)}", if (o.pct == 100) PulseColors.Sleep else PulseColors.Text)
                    }
                }
            }

            Card {
                val last = all.takeLast(14)
                SectionTitle("Last 14 nights", trailing = "hours asleep vs need")
                Bars(last.map { it.sleep?.asleepMin?.div(60.0) }, PulseColors.Sleep, height = 110.dp,
                    goal = profile.baseSleepNeedHours, labels = last.map { LocalDate.parse(it.date).dayOfMonth.toString() }, highlightLast = true)
            }
        }
    }
}

// ============================================================ STRAIN

@Composable
fun StrainScreen(vm: MainViewModel) {
    val day by vm.selectedDay.collectAsState()
    val all by vm.sortedDays.collectAsState()
    val detail by vm.detail.collectAsState()
    Column {
        DayHeader(vm)
        ScreenColumn {
            val d = day ?: run { Card { EmptyNote("No heart-rate data for this day.") }; return@ScreenColumn }
            val target = Strain.targetFor(d.recovery)
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ring(((d.strain ?: 0.0) / 21).toFloat(), PulseColors.Strain, 130.dp, 12.dp,
                        band = (target.start / 21).toFloat()..(target.endInclusive / 21).toFloat()) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(fmt1(d.strain), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = PulseColors.Strain)
                            Text("DAY STRAIN", style = MaterialTheme.typography.labelSmall, color = PulseColors.Muted)
                        }
                    }
                    Spacer(Modifier.size(16.dp))
                    Column {
                        Text(d.strain?.let { Strain.label(it) } ?: "—", style = MaterialTheme.typography.headlineSmall)
                        Text("Target %.0f–%.0f for %s recovery".format(target.start, target.endInclusive, Recovery.zone(d.recovery).lowercase()),
                            color = PulseColors.Muted, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(6.dp))
                        Text("Avg HR ${d.avgHr ?: "—"} · Max ${d.maxHrSeen ?: "—"}", style = MaterialTheme.typography.bodySmall)
                        Text("Cardio load (TRIMP) ${fmt0(d.trimp)}", style = MaterialTheme.typography.bodySmall, color = PulseColors.Muted)
                    }
                }
            }

            Card {
                SectionTitle("Heart rate")
                HeartRateChart(detail, d)
            }

            Card {
                SectionTitle("Heart-rate zones", trailing = detail?.let { "max ${it.maxHr} · rest ${it.restingHr}" })
                ZoneBars(d.zoneMinutes, detail?.let { Strain.zoneBpm(it.restingHr, it.maxHr) })
            }

            Card {
                SectionTitle("Activities")
                if (d.workouts.isEmpty()) EmptyNote("No workouts logged. Start one from your Pixel Watch, the Google Health app, or let auto-detection pick it up.")
                d.workouts.forEach { WorkoutRow(it) }
            }

            Card {
                val last = all.takeLast(14)
                SectionTitle("Last 14 days")
                Bars(last.map { it.strain }, PulseColors.Strain, height = 110.dp, labels = last.map { LocalDate.parse(it.date).dayOfMonth.toString() }, highlightLast = true)
                val week = all.takeLast(7).mapNotNull { it.strain }
                if (week.isNotEmpty()) KeyValue("7-day average", "%.1f".format(week.average()))
            }
        }
    }
}

// ============================================================ RECOVERY

@Composable
fun RecoveryScreen(vm: MainViewModel) {
    val day by vm.selectedDay.collectAsState()
    val all by vm.sortedDays.collectAsState()
    Column {
        DayHeader(vm)
        ScreenColumn {
            val d = day ?: run { Card { EmptyNote("No data for this day.") }; return@ScreenColumn }
            val color = PulseColors.recovery(d.recovery)
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ring((d.recovery ?: 0) / 100f, color, 130.dp, 12.dp) {
                        Text(d.recovery?.let { "$it%" } ?: "—", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = color)
                    }
                    Spacer(Modifier.size(16.dp))
                    Column {
                        Text(Recovery.zone(d.recovery), style = MaterialTheme.typography.headlineSmall, color = color)
                        Text(Recovery.advice(d.recovery), style = MaterialTheme.typography.bodySmall, color = PulseColors.Muted)
                    }
                }
            }

            val history = all.filter { it.date < d.date }.takeLast(30)
            fun base(sel: (com.devansh.pulse.engine.DayMetrics) -> Double?) = history.mapNotNull(sel).takeIf { it.size >= 4 }?.average()
            Card {
                SectionTitle("Contributors", trailing = "today vs 30-day baseline")
                Contributor("HRV", d.hrvMs?.let { "%.0f ms".format(it) }, base { it.hrvMs }?.let { "%.0f".format(it) }, d.recoveryParts?.hrvZ)
                Contributor("Resting HR", d.restingHr?.let { "$it bpm" }, base { it.restingHr?.toDouble() }?.let { "%.0f".format(it) }, d.recoveryParts?.rhrZ)
                Contributor("Sleep performance", d.sleep?.let { "${it.performance}%" }, null, d.recoveryParts?.sleepZ)
                Contributor("Respiratory rate", d.respRate?.let { "%.1f".format(it) }, base { it.respRate }?.let { "%.1f".format(it) }, d.recoveryParts?.respZ)
                d.skinTempDeltaC?.let { Contributor("Skin temperature", "%+.1f °C".format(it), "±0.5", if (kotlin.math.abs(it) > 0.5) -1.5 else 0.5) }
                if (d.restingHrSource.isNotEmpty()) Text("RHR source: ${d.restingHrSource}", color = PulseColors.Muted, style = MaterialTheme.typography.bodySmall)
            }

            Card {
                val last = all.takeLast(30)
                SectionTitle("Recovery · 30 days")
                Bars(last.map { it.recovery?.toDouble() }, PulseColors.Green, height = 110.dp, colorFor = { PulseColors.recovery(it.toInt()) }, highlightLast = false)
                val vals = last.mapNotNull { it.recovery }
                if (vals.isNotEmpty()) {
                    KeyValue("Average", "${vals.average().toInt()}%")
                    KeyValue("Green / Yellow / Red days", "${vals.count { it >= 67 }} / ${vals.count { it in 34..66 }} / ${vals.count { it < 34 }}")
                }
            }

            Card {
                val last = all.takeLast(30)
                val hrvLn = last.mapNotNull { it.hrvMs }.filter { it > 0 }.map { ln(it) }
                SectionTitle("HRV trend", trailing = "shaded = your normal range")
                val band = if (hrvLn.size >= 4) {
                    val m = hrvLn.average(); val sd = kotlin.math.sqrt(hrvLn.sumOf { (it - m) * (it - m) } / (hrvLn.size - 1))
                    exp(m - sd) to exp(m + sd)
                } else null
                Line(last.map { it.hrvMs }, PulseColors.Green, band = band)
            }

            Card {
                SectionTitle("Resting heart rate trend")
                Line(all.takeLast(30).map { it.restingHr?.toDouble() }, PulseColors.Red)
            }
        }
    }
}

@Composable
private fun Contributor(name: String, value: String?, baseline: String?, z: Double?) {
    val c = when {
        z == null -> PulseColors.Muted
        z >= 0.5 -> PulseColors.Green
        z >= -0.5 -> PulseColors.Yellow
        else -> PulseColors.Red
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        com.devansh.pulse.ui.components.Dot(c, 10.dp)
        Spacer(Modifier.size(10.dp))
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Column(horizontalAlignment = Alignment.End) {
            Text(value ?: "—", fontWeight = FontWeight.SemiBold)
            if (baseline != null) Text("baseline $baseline", color = PulseColors.Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

// ============================================================ STRESS

@Composable
fun StressScreen(vm: MainViewModel) {
    val day by vm.selectedDay.collectAsState()
    val detail by vm.detail.collectAsState()
    Column {
        DayHeader(vm)
        ScreenColumn {
            val pts = detail?.stress ?: emptyList()
            val levels = pts.mapNotNull { it.level }
            Card {
                SectionTitle("Stress monitor", trailing = "0 – 3 scale")
                val current = pts.lastOrNull { it.level != null }?.level
                Row {
                    Stat("Latest", current?.let { "%.1f".format(it) } ?: "—", Modifier.weight(1f), sub = Stress.label(current), color = PulseColors.Stress)
                    Stat("Average", levels.takeIf { it.isNotEmpty() }?.average()?.let { "%.1f".format(it) } ?: "—", Modifier.weight(1f))
                    Stat("High", "${levels.count { it >= 2 } * 5} min", Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
                if (pts.isEmpty()) EmptyNote("No heart-rate data yet.")
                else Bars(pts.map { it.level?.plus(0.08) }, PulseColors.Stress, height = 110.dp,
                    colorFor = { if (it >= 2.08) PulseColors.Red else if (it >= 1.08) PulseColors.Yellow else PulseColors.Green })
                Text("Grey gaps = asleep, exercising, walking or no data.", color = PulseColors.Muted, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(6.dp))
                val total = levels.size.coerceAtLeast(1)
                StatRow {
                    Stat("Low", "${levels.count { it < 1 } * 100 / total}%", Modifier.weight(1f), color = PulseColors.Green)
                    Stat("Medium", "${levels.count { it >= 1 && it < 2 } * 100 / total}%", Modifier.weight(1f), color = PulseColors.Yellow)
                    Stat("High", "${levels.count { it >= 2 } * 100 / total}%", Modifier.weight(1f), color = PulseColors.Red)
                }
            }
            Card {
                SectionTitle("Breathwork")
                Breathwork()
            }
            day?.let { d ->
                Card {
                    SectionTitle("How stress is measured")
                    Text("Each 5-minute window while you're awake and still is scored from how far your heart rate sits above resting " +
                        "(${d.restingHr ?: "—"} bpm), relative to your heart-rate reserve. Movement, workouts and sleep are excluded so walking isn't mistaken for stress.",
                        style = MaterialTheme.typography.bodySmall, color = PulseColors.Muted)
                }
            }
        }
    }
}

/** Guided resonance breathing: 4 s in, 6 s out (~6 breaths/min, the rate that maximises HRV). */
@Composable
fun Breathwork() {
    var running by remember { mutableStateOf(false) }
    var inhale by remember { mutableStateOf(true) }
    var secondsLeft by remember { mutableStateOf(120) }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        secondsLeft = 120
        var phaseElapsed = 0
        inhale = true
        while (secondsLeft > 0) {
            delay(1000)
            secondsLeft--
            phaseElapsed++
            if ((inhale && phaseElapsed >= 4) || (!inhale && phaseElapsed >= 6)) { inhale = !inhale; phaseElapsed = 0 }
        }
        running = false
    }
    val target = if (!running) 0.6f else if (inhale) 1f else 0.45f
    val scale by androidx.compose.animation.core.animateFloatAsState(
        target, tween(if (inhale) 4000 else 6000), label = "breath",
    )
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(170.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(170.dp)) {
                drawCircle(PulseColors.Stress.copy(alpha = 0.18f), radius = size.minDimension / 2 * scale)
                drawCircle(PulseColors.Stress.copy(alpha = 0.6f), radius = size.minDimension / 2 * scale * 0.6f)
            }
            Text(if (running) (if (inhale) "Breathe in" else "Breathe out") else "2 min", color = Color.White, fontWeight = FontWeight.SemiBold)
        }
        if (running) Text("${secondsLeft / 60}:${"%02d".format(secondsLeft % 60)}", color = PulseColors.Muted)
        Spacer(Modifier.height(8.dp))
        Button(onClick = { running = !running }, colors = ButtonDefaults.buttonColors(containerColor = PulseColors.Stress)) {
            Text(if (running) "Stop" else "Start slow breathing")
        }
    }
}
