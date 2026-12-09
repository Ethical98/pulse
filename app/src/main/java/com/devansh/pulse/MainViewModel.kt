package com.devansh.pulse

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.devansh.pulse.data.DayDetail
import com.devansh.pulse.engine.DayMetrics
import com.devansh.pulse.engine.HealthAge
import com.devansh.pulse.engine.Insights
import com.devansh.pulse.engine.JournalEntry
import com.devansh.pulse.engine.UserProfile
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

enum class HcState { CHECKING, NOT_INSTALLED, NEEDS_UPDATE, NEEDS_PERMISSION, READY }

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val c = (app as PulseApp).container

    val profile: StateFlow<UserProfile> = c.profiles.profile
    val days: StateFlow<Map<String, DayMetrics>> = c.metrics.days
    val journal: StateFlow<Map<String, JournalEntry>> = c.journal.entries

    private val _hcState = MutableStateFlow(HcState.CHECKING)
    val hcState = _hcState.asStateFlow()

    private val _selected = MutableStateFlow(LocalDate.now())
    val selectedDate = _selected.asStateFlow()

    private val _detail = MutableStateFlow<DayDetail?>(null)
    val detail = _detail.asStateFlow()

    private val _syncing = MutableStateFlow(false)
    val syncing = _syncing.asStateFlow()
    private val _progress = MutableStateFlow<Pair<Int, Int>?>(null)
    val progress = _progress.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    val missingOptional = MutableStateFlow<Set<String>>(emptySet())

    val selectedDay: StateFlow<DayMetrics?> = combine(days, _selected) { d, s -> d[s.toString()] }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val sortedDays: StateFlow<List<DayMetrics>> = days.map { it.values.sortedBy { d -> d.date } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val insights: StateFlow<List<Insights.Insight>> = combine(journal, days) { j, d ->
        Insights.compute(j, d.mapNotNull { (k, v) -> v.recovery?.let { k to it } }.toMap()) { LocalDate.parse(it).plusDays(1).toString() }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val healthAge: StateFlow<HealthAge.Result?> = combine(sortedDays, profile) { d, p ->
        HealthAge.compute(d.takeLast(31), p, LocalDate.now().year)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Same metric over the previous 30 days, for the "pace" comparison. */
    val healthAgePrev: StateFlow<HealthAge.Result?> = combine(sortedDays, profile) { d, p ->
        if (d.size < 45) null else HealthAge.compute(d.dropLast(30).takeLast(31), p, LocalDate.now().year)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun permissions(): Set<String> = c.hc.allRequestedPermissions()

    init {
        viewModelScope.launch {
            c.metrics.ensureLoaded()
            c.journal.load()
            checkHealthConnect()
        }
    }

    fun checkHealthConnect() {
        viewModelScope.launch {
            _hcState.value = when (c.hc.sdkStatus()) {
                androidx.health.connect.client.HealthConnectClient.SDK_UNAVAILABLE -> HcState.NOT_INSTALLED
                androidx.health.connect.client.HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HcState.NEEDS_UPDATE
                else -> if (c.hc.hasEssentials()) HcState.READY else HcState.NEEDS_PERMISSION
            }
            if (_hcState.value == HcState.READY) {
                missingOptional.value = c.hc.allRequestedPermissions() - c.hc.granted()
                refresh()
            }
        }
    }

    fun playStoreIntent() = c.hc.playStoreIntent()

    private var refreshJob: Job? = null
    fun refresh() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            _syncing.value = true
            _error.value = null
            try {
                val history = if (HealthConnectManagerHistory.granted(c)) 90 else 30
                c.repo.refresh(backfillDays = history) { done, total -> _progress.value = if (total > 3) done to total else null }
                loadDetail()
            } catch (e: Exception) {
                _error.value = e.message ?: "Sync failed"
            } finally {
                _syncing.value = false
                _progress.value = null
            }
        }
    }

    fun select(date: LocalDate) {
        if (date.isAfter(LocalDate.now())) return
        _selected.value = date
        viewModelScope.launch {
            if (days.value[date.toString()] == null) refresh()
            loadDetail()
        }
    }

    private suspend fun loadDetail() {
        _detail.value = try { c.repo.detail(_selected.value) } catch (_: Exception) { null }
    }

    fun updateProfile(p: UserProfile, recompute: Boolean) {
        c.profiles.update(p)
        if (recompute) viewModelScope.launch {
            _syncing.value = true
            try {
                c.repo.recomputeAll { done, total -> _progress.value = done to total }
                loadDetail()
            } finally {
                _syncing.value = false; _progress.value = null
            }
        }
    }

    fun saveJournal(entry: JournalEntry) { viewModelScope.launch { c.journal.put(entry) } }

    var onboarded: Boolean
        get() = c.profiles.onboarded
        set(v) { c.profiles.onboarded = v }
}

private object HealthConnectManagerHistory {
    suspend fun granted(c: AppContainer): Boolean =
        com.devansh.pulse.data.HealthConnectManager.PERMISSION_HISTORY in c.hc.granted()
}
