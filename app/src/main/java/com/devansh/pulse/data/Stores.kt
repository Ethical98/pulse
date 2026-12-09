package com.devansh.pulse.data

import android.content.Context
import com.devansh.pulse.engine.DayMetrics
import com.devansh.pulse.engine.JournalEntry
import com.devansh.pulse.engine.UserProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File

val PulseJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

/** Small JSON-file key/value store (atomic writes). Keeps the app dependency-light — no database needed. */
private class JsonFileMap<V>(private val file: File, private val valueSerializer: kotlinx.serialization.KSerializer<V>) {
    private val mutex = Mutex()
    private val ser = MapSerializer(String.serializer(), valueSerializer)

    suspend fun load(): Map<String, V> = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!file.exists()) emptyMap()
            else try { PulseJson.decodeFromString(ser, file.readText()) } catch (_: Exception) { emptyMap() }
        }
    }

    suspend fun save(map: Map<String, V>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(PulseJson.encodeToString(ser, map))
            if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
            Unit
        }
    }
}

class MetricsStore(context: Context) {
    private val backing = JsonFileMap(File(context.filesDir, "day_metrics.json"), DayMetrics.serializer())
    private val _days = MutableStateFlow<Map<String, DayMetrics>>(emptyMap())
    val days: StateFlow<Map<String, DayMetrics>> = _days.asStateFlow()
    private var loaded = false

    suspend fun ensureLoaded() {
        if (!loaded) { _days.value = backing.load(); loaded = true }
    }

    suspend fun put(list: Collection<DayMetrics>) {
        ensureLoaded()
        val m = _days.value.toMutableMap()
        list.forEach { m[it.date] = it }
        // Keep ~13 months.
        val keep = m.keys.sorted().takeLast(400).toSet()
        val trimmed = m.filterKeys { it in keep }
        _days.value = trimmed
        backing.save(trimmed)
    }

    suspend fun clear() { _days.value = emptyMap(); backing.save(emptyMap()) }
}

class JournalStore(context: Context) {
    private val backing = JsonFileMap(File(context.filesDir, "journal.json"), JournalEntry.serializer())
    private val _entries = MutableStateFlow<Map<String, JournalEntry>>(emptyMap())
    val entries: StateFlow<Map<String, JournalEntry>> = _entries.asStateFlow()

    suspend fun load() { _entries.value = backing.load() }

    suspend fun put(entry: JournalEntry) {
        val m = _entries.value.toMutableMap().apply { put(entry.date, entry) }
        _entries.value = m
        backing.save(m)
    }
}

class ProfileStore(context: Context) {
    private val prefs = context.getSharedPreferences("pulse", Context.MODE_PRIVATE)
    private val _profile = MutableStateFlow(read())
    val profile: StateFlow<UserProfile> = _profile.asStateFlow()

    private fun read(): UserProfile = prefs.getString("profile", null)?.let {
        try { PulseJson.decodeFromString(UserProfile.serializer(), it) } catch (_: Exception) { null }
    } ?: UserProfile()

    fun update(p: UserProfile) {
        prefs.edit().putString("profile", PulseJson.encodeToString(UserProfile.serializer(), p)).apply()
        _profile.value = p
    }

    var onboarded: Boolean
        get() = prefs.getBoolean("onboarded", false)
        set(v) { prefs.edit().putBoolean("onboarded", v).apply() }

    /** Generic flags for "already notified" bookkeeping. */
    fun flag(key: String): String? = prefs.getString("flag_$key", null)
    fun setFlag(key: String, value: String) = prefs.edit().putString("flag_$key", value).apply()
}
