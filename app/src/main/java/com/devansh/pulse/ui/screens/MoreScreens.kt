package com.devansh.pulse.ui.screens

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.devansh.pulse.MainViewModel
import com.devansh.pulse.engine.DayMetrics
import com.devansh.pulse.engine.Insights
import com.devansh.pulse.engine.JournalEntry
import com.devansh.pulse.engine.Sex
import com.devansh.pulse.engine.Sleep
import com.devansh.pulse.engine.UserProfile
import com.devansh.pulse.ui.components.Bars
import com.devansh.pulse.ui.components.BigNumber
import com.devansh.pulse.ui.components.Card
import com.devansh.pulse.ui.components.EmptyNote
import com.devansh.pulse.ui.components.KeyValue
import com.devansh.pulse.ui.components.Line
import com.devansh.pulse.ui.components.SectionTitle
import com.devansh.pulse.ui.theme.PulseColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter

// ============================================================ MORE

@Composable
fun MoreScreen(open: (String) -> Unit) {
    ScreenColumn {
        Text("More", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(vertical = 8.dp))
        MoreItem(Icons.Filled.Favorite, "Recovery", "HRV, resting HR and contributors") { open("recovery") }
        MoreItem(Icons.Filled.Spa, "Stress monitor", "Live stress and breathwork") { open("stress") }
        MoreItem(Icons.Filled.Insights, "Trends", "7, 30 and 90-day performance") { open("trends") }
        MoreItem(Icons.Filled.Book, "Journal", "Log behaviours, see what moves recovery") { open("journal") }
        MoreItem(Icons.Filled.SelfImprovement, "Health age", "Your pace of ageing estimate") { open("healthage") }
        MoreItem(Icons.Filled.Settings, "Profile & settings", "Body stats, goals, notifications") { open("settings") }
    }
}

@Composable
private fun MoreItem(icon: ImageVector, title: String, sub: String, onClick: () -> Unit) {
    Card(Modifier.clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = PulseColors.Green, modifier = Modifier.size(26.dp))
            Spacer(Modifier.size(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(sub, color = PulseColors.Muted, style = MaterialTheme.typography.bodySmall)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = PulseColors.Muted)
        }
    }
}

// ============================================================ TRENDS

@Composable
fun TrendsScreen(vm: MainViewModel) {
    val all by vm.sortedDays.collectAsState()
    val profile by vm.profile.collectAsState()
    var range by remember { mutableStateOf(30) }
    ScreenColumn {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(7, 30, 90).forEach { r -> FilterChip(selected = range == r, onClick = { range = r }, label = { Text("$r days") }) }
        }
        val d = all.takeLast(range)
        val prev = all.dropLast(range).takeLast(range)
        TrendCard("Recovery", "%", d, prev, PulseColors.Green) { it.recovery?.toDouble() }
        TrendCard("Day strain", "", d, prev, PulseColors.Strain) { it.strain }
        TrendCard("Hours asleep", "h", d, prev, PulseColors.Sleep) { it.sleep?.asleepMin?.div(60.0) }
        TrendCard("Sleep performance", "%", d, prev, PulseColors.Sleep) { it.sleep?.performance?.toDouble() }
        TrendCard("HRV", "ms", d, prev, PulseColors.Green, line = true) { it.hrvMs }
        TrendCard("Resting HR", "bpm", d, prev, PulseColors.Red, line = true, lowerIsBetter = true) { it.restingHr?.toDouble() }
        TrendCard("Active calories", "kcal", d, prev, PulseColors.Calories, goal = profile.activeKcalGoal.toDouble()) { it.activeKcal.takeIf { v -> v > 0 } }
        TrendCard("Steps", "", d, prev, PulseColors.Steps, goal = profile.stepGoal.toDouble()) { it.steps.toDouble().takeIf { v -> v > 0 } }
        TrendCard("Zone 2+ minutes", "min", d, prev, PulseColors.Yellow) { it.zoneMinutes.drop(1).sum() }
        TrendCard("Weight", "kg", d, prev, PulseColors.Muted, line = true, lowerIsBetter = true) { it.weightKg }
        TrendCard("Respiratory rate", "rpm", d, prev, PulseColors.Muted, line = true) { it.respRate }
    }
}

@Composable
private fun TrendCard(
    title: String, unit: String, d: List<DayMetrics>, prev: List<DayMetrics>, color: androidx.compose.ui.graphics.Color,
    line: Boolean = false, lowerIsBetter: Boolean = false, goal: Double? = null, sel: (DayMetrics) -> Double?,
) {
    val vals = d.map(sel)
    val present = vals.filterNotNull()
    if (present.isEmpty()) return
    val avg = present.average()
    val prevAvg = prev.mapNotNull(sel).takeIf { it.isNotEmpty() }?.average()
    Card {
        val change = prevAvg?.let { if (it != 0.0) (avg - it) / it * 100 else null }
        val trailing = change?.let { "%+.0f%% vs prior".format(it) }
        SectionTitle(title, trailing = trailing)
        Row(verticalAlignment = Alignment.Bottom) {
            BigNumber(if (avg >= 100) "%,.0f".format(avg) else "%.1f".format(avg), unit.ifEmpty { null }, color, 26)
            Text("  avg", color = PulseColors.Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 4.dp))
            Spacer(Modifier.weight(1f))
            if (change != null) {
                val good = if (lowerIsBetter) change < 0 else change > 0
                Text(if (good) "Improving" else if (kotlin.math.abs(change) < 2) "Steady" else "Declining",
                    color = if (kotlin.math.abs(change) < 2) PulseColors.Muted else if (good) PulseColors.Green else PulseColors.Yellow,
                    style = MaterialTheme.typography.bodySmall)
            }
        }
        Spacer(Modifier.height(8.dp))
        if (line) Line(vals, color, height = 90.dp, dots = d.size <= 30)
        else Bars(vals, color, height = 90.dp, goal = goal)
    }
}

// ============================================================ JOURNAL

@Composable
fun JournalScreen(vm: MainViewModel) {
    val entries by vm.journal.collectAsState()
    val insights by vm.insights.collectAsState()
    var date by remember { mutableStateOf(LocalDate.now().minusDays(1)) }
    val existing = entries[date.toString()]
    var answers by remember(date, existing) { mutableStateOf(existing?.answers ?: emptyMap()) }
    var note by remember(date, existing) { mutableStateOf(existing?.note ?: "") }
    var saved by remember(date) { mutableStateOf(false) }

    ScreenColumn {
        Card {
            SectionTitle("Journal")
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { date = date.minusDays(1) }) { Text("‹") }
                Text(
                    date.format(DateTimeFormatter.ofPattern("EEE d MMM")) + if (date == LocalDate.now().minusDays(1)) " (yesterday)" else "",
                    Modifier.weight(1f).padding(horizontal = 8.dp), style = MaterialTheme.typography.titleMedium,
                )
                OutlinedButton(onClick = { if (date < LocalDate.now()) date = date.plusDays(1) }) { Text("›") }
            }
            Text("What did you do on this day? Pulse compares your next-morning recovery with and without each behaviour.",
                color = PulseColors.Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 8.dp))
            Insights.BEHAVIOURS.forEach { (key, label) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, Modifier.weight(1f))
                    FilterChip(selected = answers[key] == true, onClick = { answers = answers + (key to true); saved = false }, label = { Text("Yes") })
                    Spacer(Modifier.size(6.dp))
                    FilterChip(selected = answers[key] == false, onClick = { answers = answers + (key to false); saved = false }, label = { Text("No") })
                }
            }
            OutlinedTextField(note, { note = it; saved = false }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("Note") })
            Spacer(Modifier.height(10.dp))
            Button(onClick = { vm.saveJournal(JournalEntry(date.toString(), answers, note)); saved = true }, Modifier.fillMaxWidth()) {
                Text(if (saved) "Saved ✓" else "Save entry")
            }
        }
        Card {
            SectionTitle("What affects your recovery")
            if (insights.isEmpty()) EmptyNote("Log at least 3 'yes' and 3 'no' days for a behaviour to see its impact.")
            insights.forEach { ins ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(ins.label)
                        Text("${ins.withN} yes · ${ins.withoutN} no days", color = PulseColors.Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    Text("%+d%%".format(ins.deltaPct), fontWeight = FontWeight.Bold, fontSize = 18.sp,
                        color = if (ins.deltaPct >= 0) PulseColors.Green else PulseColors.Red)
                }
            }
        }
    }
}

// ============================================================ HEALTH AGE

@Composable
fun HealthAgeScreen(vm: MainViewModel) {
    val r by vm.healthAge.collectAsState()
    val prev by vm.healthAgePrev.collectAsState()
    ScreenColumn {
        val res = r
        if (res == null) { Card { EmptyNote("Needs at least 7 complete days of data.") }; return@ScreenColumn }
        Card {
            SectionTitle("Health age")
            BigNumber("%.1f".format(res.healthAge), "years", if (res.delta <= 0) PulseColors.Green else PulseColors.Yellow, 48)
            Text(
                (if (res.delta <= 0) "%.1f years younger" else "%.1f years older").format(kotlin.math.abs(res.delta)) + " than your age of ${res.chronological}",
                color = PulseColors.Muted,
            )
            prev?.let { p ->
                val change = res.healthAge - p.healthAge
                Spacer(Modifier.height(8.dp))
                KeyValue("Change vs previous 30 days", "%+.1f years".format(change), if (change <= 0) PulseColors.Green else PulseColors.Yellow)
                // Pace of ageing: how many "health years" pass per calendar year at this rate.
                val pace = 1.0 + change * 12
                KeyValue("Pace of ageing", "%.1f× ".format(pace.coerceIn(-3.0, 3.0)), if (pace <= 1) PulseColors.Green else PulseColors.Yellow)
            }
        }
        Card {
            SectionTitle("What's driving it", trailing = "years ±")
            res.factors.forEach { f ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(f.name)
                        Text("${f.value} · target ${f.target}", color = PulseColors.Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    Text("%+.1f".format(f.years), fontWeight = FontWeight.Bold, color = if (f.years <= 0) PulseColors.Green else PulseColors.Yellow)
                }
            }
        }
        Card {
            Text("Health age is an estimate built from published associations between these markers and longevity. It's for motivation, not diagnosis.",
                color = PulseColors.Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

// ============================================================ SETTINGS

@Composable
fun SettingsScreen(vm: MainViewModel, requestPermissions: () -> Unit) {
    val p by vm.profile.collectAsState()
    val missing by vm.missingOptional.collectAsState()
    val syncing by vm.syncing.collectAsState()
    val progress by vm.progress.collectAsState()
    val ctx = LocalContext.current
    var sex by remember(p) { mutableStateOf(p.sex) }
    var birth by remember(p) { mutableStateOf(p.birthYear.toString()) }
    var height by remember(p) { mutableStateOf(p.heightCm.toInt().toString()) }
    var weight by remember(p) { mutableStateOf("%.1f".format(p.weightKg)) }
    var maxHr by remember(p) { mutableStateOf(p.maxHrOverride?.toString() ?: "") }
    var need by remember(p) { mutableStateOf(p.baseSleepNeedHours.toString()) }
    var wake by remember(p) { mutableStateOf("%02d:%02d".format(p.wakeMinutes / 60, p.wakeMinutes % 60)) }
    var stepGoal by remember(p) { mutableStateOf(p.stepGoal.toString()) }
    var kcalGoal by remember(p) { mutableStateOf(p.activeKcalGoal.toString()) }

    ScreenColumn {
        Card {
            SectionTitle("Body")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = sex == Sex.MALE, onClick = { sex = Sex.MALE }, label = { Text("Male") })
                FilterChip(selected = sex == Sex.FEMALE, onClick = { sex = Sex.FEMALE }, label = { Text("Female") })
            }
            NumField("Birth year", birth) { birth = it }
            NumField("Height (cm)", height) { height = it }
            NumField("Weight (kg) — Health Connect weight overrides", weight) { weight = it }
            NumField("Max heart rate (blank = auto)", maxHr) { maxHr = it }
        }
        Card {
            SectionTitle("Goals & sleep")
            NumField("Daily active calorie goal", kcalGoal) { kcalGoal = it }
            NumField("Daily step goal", stepGoal) { stepGoal = it }
            NumField("Baseline sleep need (hours)", need) { need = it }
            OutlinedTextField(wake, { wake = it }, Modifier.fillMaxWidth().padding(vertical = 4.dp), label = { Text("Wake time (HH:MM, 24h)") }, singleLine = true)
        }
        Card {
            SectionTitle("Notifications")
            Toggle("Morning recovery", p.notifyRecovery) { vm.updateProfile(p.copy(notifyRecovery = it), false) }
            Toggle("Bedtime reminder", p.notifyBedtime) { vm.updateProfile(p.copy(notifyBedtime = it), false) }
            Toggle("High stress alerts", p.notifyStress) { vm.updateProfile(p.copy(notifyStress = it), false) }
        }
        Button(
            onClick = {
                val wm = wake.split(":").let { parts -> (parts.getOrNull(0)?.toIntOrNull() ?: 7) * 60 + (parts.getOrNull(1)?.toIntOrNull() ?: 0) }
                val np = p.copy(
                    sex = sex,
                    birthYear = birth.toIntOrNull()?.coerceIn(1920, LocalDate.now().year - 10) ?: p.birthYear,
                    heightCm = height.toDoubleOrNull()?.coerceIn(120.0, 230.0) ?: p.heightCm,
                    weightKg = weight.toDoubleOrNull()?.coerceIn(30.0, 250.0) ?: p.weightKg,
                    maxHrOverride = maxHr.toIntOrNull()?.coerceIn(120, 230),
                    baseSleepNeedHours = need.toDoubleOrNull()?.coerceIn(5.0, 10.0) ?: p.baseSleepNeedHours,
                    wakeMinutes = wm.coerceIn(0, 1439),
                    stepGoal = stepGoal.toIntOrNull()?.coerceIn(1000, 50000) ?: p.stepGoal,
                    activeKcalGoal = kcalGoal.toIntOrNull()?.coerceIn(100, 3000) ?: p.activeKcalGoal,
                )
                val physiologyChanged = np.sex != p.sex || np.birthYear != p.birthYear || np.heightCm != p.heightCm ||
                    np.weightKg != p.weightKg || np.maxHrOverride != p.maxHrOverride || np.baseSleepNeedHours != p.baseSleepNeedHours
                vm.updateProfile(np, physiologyChanged)
            },
            modifier = Modifier.fillMaxWidth(), enabled = !syncing,
        ) { Text(progress?.let { "Recalculating ${it.first}/${it.second}…" } ?: "Save profile") }

        Card {
            SectionTitle("Data")
            if (missing.isNotEmpty()) {
                Text("${missing.size} optional permission(s) not granted — some metrics may be missing.", color = PulseColors.Yellow, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(6.dp))
            }
            OutlinedButton(onClick = requestPermissions, modifier = Modifier.fillMaxWidth()) { Text("Review Health Connect permissions") }
            OutlinedButton(onClick = {
                val i = Intent("androidx.health.ACTION_HEALTH_CONNECT_SETTINGS")
                try { ctx.startActivity(i) } catch (_: Exception) { }
            }, modifier = Modifier.fillMaxWidth()) { Text("Open Health Connect") }
            OutlinedButton(onClick = { vm.refresh() }, modifier = Modifier.fillMaxWidth(), enabled = !syncing) { Text(if (syncing) "Syncing…" else "Refresh now") }
            OutlinedButton(onClick = { vm.updateProfile(p, true) }, modifier = Modifier.fillMaxWidth(), enabled = !syncing) { Text("Rebuild 60-day history") }
        }
        Card {
            SectionTitle("About the numbers")
            Text(
                "Active calories: total − BMR per hour (Mifflin–St Jeor or Google Health BMR). Strain: Banister TRIMP on heart-rate reserve, mapped to 0–21. " +
                    "Recovery: HRV, resting HR, sleep performance and respiratory rate vs your 30-day baseline. Sleep need: baseline + strain + debt − naps. " +
                    "All processing happens on this phone; nothing is uploaded.",
                color = PulseColors.Muted, style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun NumField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth().padding(vertical = 4.dp), label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}

@Composable
private fun Toggle(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(value, onChange, colors = SwitchDefaults.colors(checkedTrackColor = PulseColors.Green))
    }
}

// ============================================================ ONBOARDING

@Composable
fun OnboardingScreen(state: com.devansh.pulse.HcState, onGrant: () -> Unit, onInstall: () -> Unit, onRetry: () -> Unit) {
    ScreenColumn {
        Spacer(Modifier.height(40.dp))
        Text("Pulse", fontSize = 44.sp, fontWeight = FontWeight.Bold, color = PulseColors.Green)
        Text("Recovery, strain, sleep and true active calories from your Fitbit Air and Pixel.", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(16.dp))
        Card {
            SectionTitle("Before you start")
            Text("1. Open the Google Health app → profile → Settings → Health Connect, and turn on sharing for all data types.", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(6.dp))
            Text("2. Grant Pulse read access below. Data stays on your phone.", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(6.dp))
            Text("3. Set your profile (age, height, sex) in Settings so BMR and heart-rate zones are accurate.", style = MaterialTheme.typography.bodyMedium)
        }
        when (state) {
            com.devansh.pulse.HcState.NOT_INSTALLED, com.devansh.pulse.HcState.NEEDS_UPDATE -> {
                Text("Health Connect needs to be installed or updated.", color = PulseColors.Yellow)
                Button(onClick = onInstall, Modifier.fillMaxWidth()) { Text("Get Health Connect") }
                OutlinedButton(onClick = onRetry, Modifier.fillMaxWidth()) { Text("I've installed it") }
            }
            else -> Button(
                onClick = onGrant, Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PulseColors.Green),
            ) { Text("Connect Health Connect", fontWeight = FontWeight.Bold) }
        }
    }
}
