package app.cuelens

import android.net.Uri
import app.cuelens.engine.DeviceStorage
import app.cuelens.engine.InvalidDocument
import app.cuelens.engine.LowSpace
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.cuelens.core.Diagnostics
import app.cuelens.core.Failure
import app.cuelens.domain.Appearance
import app.cuelens.domain.LocalData
import app.cuelens.domain.Preferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

enum class Check { Idle, Running, Passed, LowStorage, Invalid, Failed, CleanupFailed }

data class AppState(
    val check: Check = Check.Idle,
    val appearance: Appearance = Appearance.System,
    val themeReady: Boolean = false,
    val recovered: Boolean = false,
    val scriptCount: Int? = null,
    val freeBytes: Long? = null,
    val saving: Boolean = false,
    val failures: Set<Failure> = emptySet(),
)

class AppModel(
    private val preferences: Preferences,
    private val local: LocalData,
    private val files: DeviceStorage,
    private val diagnostics: Diagnostics,
) : ViewModel() {
    private val mutable = MutableStateFlow(AppState())
    val state = mutable.asStateFlow()
    private var preferencesJob: Job? = null
    private var databaseJob: Job? = null
    private var spaceJob: Job? = null
    private var pending: Appearance? = null

    private fun cleanStaging() {
        viewModelScope.launch {
            try {
                files.recoverStaging()
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                mutable.update { it.copy(check = Check.CleanupFailed) }
            }
        }
    }

    fun checkDocument(uri: Uri) {
        if (state.value.check == Check.Running) return
        mutable.update { it.copy(check = Check.Running) }
        viewModelScope.launch {
            val result = try {
                files.recoverStaging()
                files.checkDocument(uri)
                Check.Passed
            } catch (error: Exception) {
                when (error) {
                    is CancellationException -> throw error
                    is LowSpace -> Check.LowStorage
                    is InvalidDocument -> Check.Invalid
                    else -> Check.Failed
                }
            }
            mutable.update { it.copy(check = result) }
            refreshSpace()
        }
    }

    init {
        observeAppearance()
        cleanStaging()
        // Do not block navigation indefinitely on a stalled filesystem.
        viewModelScope.launch {
            delay(750)
            if (!state.value.themeReady) mutable.update { it.copy(themeReady = true) }
        }
    }

    fun startDetails() {
        observeCount()
        refreshSpace()
    }

    fun stopDetails() {
        databaseJob?.cancel()
        spaceJob?.cancel()
    }

    private fun observeAppearance() {
        preferencesJob?.cancel()
        preferencesJob = viewModelScope.launch {
            flow { emitAll(preferences.theme) }
                .catch { fail(Failure.ReadPreferences, it) }
                .collect { value ->
                    mutable.update {
                        it.copy(appearance = value.appearance, recovered = value.recovered,
                            themeReady = true, failures = it.failures - Failure.ReadPreferences)
                    }
                }
        }
    }

    private fun observeCount() {
        databaseJob?.cancel()
        databaseJob = viewModelScope.launch {
            flow { emitAll(local.scriptCount) }
                .catch { fail(Failure.ReadDatabase, it) }
                .collect { count ->
                    mutable.update { it.copy(scriptCount = count, failures = it.failures - Failure.ReadDatabase) }
                }
        }
    }

    fun refreshSpace() {
        spaceJob?.cancel()
        spaceJob = viewModelScope.launch {
            try {
                val bytes = files.availableBytes()
                mutable.update { it.copy(freeBytes = bytes, failures = it.failures - Failure.ReadSpace) }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                mutable.update { it.copy(freeBytes = null) }
                fail(Failure.ReadSpace, error)
            }
        }
    }

    fun select(value: Appearance) {
        if (state.value.saving) return
        mutable.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                preferences.setAppearance(value)
                pending = null
                mutable.update { it.copy(failures = it.failures - Failure.SavePreferences) }
                if (Failure.ReadPreferences in state.value.failures) observeAppearance()
            } catch (error: Exception) {
                pending = value
                fail(Failure.SavePreferences, error)
            } finally {
                mutable.update { it.copy(saving = false) }
            }
        }
    }

    fun retry(failure: Failure) {
        when (failure) {
            Failure.ReadPreferences -> observeAppearance()
            Failure.ReadDatabase -> observeCount()
            Failure.ReadSpace -> refreshSpace()
            Failure.SavePreferences -> pending?.let(::select)
        }
    }

    private fun fail(failure: Failure, error: Throwable) {
        if (error is CancellationException || error !is Exception) throw error
        diagnostics.report(failure)
        mutable.update {
            it.copy(failures = it.failures + failure, themeReady = it.themeReady || failure == Failure.ReadPreferences)
        }
    }
}
