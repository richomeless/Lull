package com.richomeless.lull.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.richomeless.lull.data.AppEntry
import com.richomeless.lull.data.BackgroundMode
import com.richomeless.lull.data.PolicyRepository
import com.richomeless.lull.shizuku.ShizukuManager
import com.richomeless.lull.shizuku.ShizukuStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LullUiState(
    val shizukuStatus: ShizukuStatus = ShizukuStatus.NOT_RUNNING,
    val apps: List<AppEntry> = emptyList(),
    val isLoading: Boolean = false,
    val searchQuery: String = "",
    val showSystemApps: Boolean = false,
    val restrictedFirst: Boolean = true,
    /** Packages with a write currently in flight. */
    val busyPackages: Set<String> = emptySet(),
    /** (done, total) while a bulk action runs, null otherwise. */
    val bulkProgress: Pair<Int, Int>? = null,
    /** One-shot message for a Snackbar; cleared once shown. */
    val message: String? = null,
    /** One-shot error detail for a dialog; cleared once dismissed. */
    val errorDetail: String? = null,
) {
    val visibleApps: List<AppEntry>
        get() {
            val query = searchQuery.trim().lowercase()
            val filtered = apps.filter { app ->
                (showSystemApps || !app.isSystem) &&
                    (query.isEmpty() ||
                        app.label.lowercase().contains(query) ||
                        app.packageName.lowercase().contains(query))
            }
            return if (restrictedFirst) {
                filtered.sortedWith(
                    compareByDescending<AppEntry> { it.isRestricted }
                        .thenBy { it.label.lowercase() }
                )
            } else {
                filtered.sortedBy { it.label.lowercase() }
            }
        }

    val runRestrictedCount: Int
        get() = apps.count { !it.isSystem && it.mode == BackgroundMode.REDUCED }
    val dataRestrictedCount: Int
        get() = apps.count { !it.isSystem && it.dataRestricted }
}

class LullViewModel(application: Application) : AndroidViewModel(application) {

    val shizuku = ShizukuManager(application)
    private val repository = PolicyRepository(application, shizuku)

    private val _state = MutableStateFlow(LullUiState())
    val state: StateFlow<LullUiState> = _state.asStateFlow()

    init {
        shizuku.addBinderListeners { refreshStatus() }
        refreshStatus()
    }

    fun refreshStatus() {
        val status = shizuku.status()
        _state.update { it.copy(shizukuStatus = status) }
        if (status == ShizukuStatus.READY && _state.value.apps.isEmpty()) {
            loadApps()
        }
    }

    fun requestPermission(onDenied: () -> Unit) {
        shizuku.requestPermission { granted ->
            refreshStatus()
            if (!granted) onDenied()
        }
    }

    fun loadApps() {
        if (_state.value.isLoading) return
        _state.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            runCatching { repository.loadApps() }
                .onSuccess { apps ->
                    _state.update {
                        it.copy(apps = apps, isLoading = false, shizukuStatus = ShizukuStatus.READY)
                    }
                }
                .onFailure { error ->
                    _state.update {
                        it.copy(
                            isLoading = false,
                            shizukuStatus = shizuku.status(),
                            errorDetail = error.message ?: error.toString(),
                        )
                    }
                }
        }
    }

    fun setSearchQuery(query: String) = _state.update { it.copy(searchQuery = query) }

    fun setShowSystemApps(show: Boolean) = _state.update { it.copy(showSystemApps = show) }

    fun setRestrictedFirst(value: Boolean) = _state.update { it.copy(restrictedFirst = value) }

    /** Quick run toggle: on = Auto (or stays Unrestricted), off = Reduced. */
    fun setRunInBackground(app: AppEntry, enabled: Boolean) {
        val target = if (enabled) BackgroundMode.AUTO else BackgroundMode.REDUCED
        if (enabled && app.mode == BackgroundMode.UNRESTRICTED) return
        if (app.mode == target) return
        setMode(app, target)
    }

    fun setMode(app: AppEntry, mode: BackgroundMode) {
        if (app.mode == mode || app.packageName in _state.value.busyPackages) return
        launchWrite(app) { repository.setMode(app.packageName, mode) }
    }

    /** Quick data toggle: on = background data allowed, off = restricted. */
    fun setBackgroundDataAllowed(app: AppEntry, allowed: Boolean) {
        val restricted = !allowed
        if (app.dataRestricted == restricted || app.packageName in _state.value.busyPackages) return
        launchWrite(app) { repository.setDataRestricted(app.uid, restricted) }
    }

    private fun launchWrite(app: AppEntry, write: suspend () -> Unit) {
        _state.update { it.copy(busyPackages = it.busyPackages + app.packageName) }
        viewModelScope.launch {
            runCatching {
                write()
                repository.loadApps()
            }.onSuccess { apps ->
                _state.update {
                    it.copy(apps = apps, busyPackages = it.busyPackages - app.packageName)
                }
            }.onFailure { error ->
                // Re-read so the switches snap back to the real state.
                val apps = runCatching { repository.loadApps() }.getOrNull()
                _state.update {
                    it.copy(
                        apps = apps ?: it.apps,
                        busyPackages = it.busyPackages - app.packageName,
                        shizukuStatus = shizuku.status(),
                        errorDetail = error.message ?: error.toString(),
                    )
                }
            }
        }
    }

    /** Restrict (or allow) every currently visible app: run mode + data. */
    fun bulkApply(restrict: Boolean, onDone: (failures: Int, firstError: String?) -> Unit) {
        val targets = _state.value.visibleApps
        if (targets.isEmpty() || _state.value.bulkProgress != null) return
        _state.update { it.copy(bulkProgress = 0 to targets.size) }
        viewModelScope.launch {
            var failures = 0
            var firstError: String? = null
            targets.forEachIndexed { index, app ->
                val failure = runCatching {
                    repository.applyWithoutVerify(
                        app = app,
                        mode = if (restrict) BackgroundMode.REDUCED else BackgroundMode.AUTO,
                        dataRestricted = restrict,
                    )
                }.getOrElse { it.message ?: it.toString() }
                if (failure != null) {
                    failures++
                    if (firstError == null) firstError = failure
                }
                _state.update { it.copy(bulkProgress = (index + 1) to targets.size) }
            }
            // One verification re-read for the whole batch.
            val apps = runCatching { repository.loadApps() }.getOrNull()
            _state.update {
                it.copy(
                    apps = apps ?: it.apps,
                    bulkProgress = null,
                    shizukuStatus = shizuku.status(),
                )
            }
            onDone(failures, firstError)
        }
    }

    fun showMessage(message: String) = _state.update { it.copy(message = message) }
    fun consumeMessage() = _state.update { it.copy(message = null) }
    fun consumeError() = _state.update { it.copy(errorDetail = null) }
}
