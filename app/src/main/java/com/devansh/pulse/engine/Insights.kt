package com.devansh.pulse.engine

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/** Whoop-style Journal: log yesterday's behaviours, learn how each one moves your next-day recovery. */
object Insights {

    val BEHAVIOURS = listOf(
        "alcohol" to "Alcohol",
        "late_caffeine" to "Caffeine after 2 PM",
        "late_meal" to "Late meal (< 2 h before bed)",
        "screen_bed" to "Screens in bed",
        "meditation" to "Meditation / breathwork",
        "stretching" to "Stretching / mobility",
        "hydrated" to "Hit hydration goal",
        "sauna" to "Sauna / hot shower",
        "cold" to "Cold exposure",
        "travel" to "Travel",
        "sick" to "Felt sick",
        "stressful" to "Stressful day",
        "reading" to "Read before bed",
        "magnesium" to "Magnesium",
        "shared_bed" to "Shared bed",
        "high_protein" to "High-protein day",
    )

    data class Insight(val key: String, val label: String, val deltaPct: Int, val withN: Int, val withoutN: Int)

    /**
     * For each behaviour logged on day D, compare recovery on D+1 when "yes" vs "no".
     * Needs ≥ 3 of each to report.
     */
    fun compute(journal: Map<String, JournalEntry>, recoveryByDate: Map<String, Int>, nextDay: (String) -> String): List<Insight> {
        return BEHAVIOURS.mapNotNull { (key, label) ->
            val yes = ArrayList<Int>(); val no = ArrayList<Int>()
            journal.forEach { (date, entry) ->
                val ans = entry.answers[key] ?: return@forEach
                val rec = recoveryByDate[nextDay(date)] ?: return@forEach
                if (ans) yes += rec else no += rec
            }
            if (yes.size < 3 || no.size < 3) null
            else Insight(key, label, (yes.average() - no.average()).roundToInt(), yes.size, no.size)
        }.sortedByDescending { kotlin.math.abs(it.deltaPct) }
    }
}

@Serializable
data class JournalEntry(val date: String, val answers: Map<String, Boolean> = emptyMap(), val note: String = "")
