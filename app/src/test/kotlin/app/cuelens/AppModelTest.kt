package app.cuelens

import app.cuelens.core.Diagnostics
import app.cuelens.core.Failure
import app.cuelens.domain.*
import app.cuelens.engine.DeviceStorage
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class AppModelTest {
    private fun storage(read: suspend () -> Long) = object : DeviceStorage {
        override suspend fun availableBytes() = read()
        override suspend fun recoverStaging() = Unit
        override suspend fun checkDocument(uri: android.net.Uri) = error("Unexpected file check")
    }
    private val events = mutableListOf<Failure>()
    private var broken = false
    private val mode = MutableStateFlow(Appearance.System)
    private val preferences = object : Preferences {
        override val theme get() = mode.map { ThemePreference(it) }
        override suspend fun setAppearance(value: Appearance) {
            if (broken) throw IOException("sensitive content")
            mode.value = value
        }
    }
    private val data = object : LocalData {
        override val scriptCount = flow {
            if (broken) throw IOException("private path")
            emit(3)
        }
    }

    @Before fun setUp() = Dispatchers.setMain(StandardTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun failedWriteRetainsSavedThemeAndRetriesExactSelection() = runTest {
        val model = AppModel(preferences, data, storage { 42L }, Diagnostics(events::add))
        runCurrent()
        broken = true
        model.select(Appearance.Dark)
        runCurrent()
        assertEquals(Appearance.System, model.state.value.appearance)
        assertEquals(listOf(Failure.SavePreferences), events)
        assertFalse(model.state.value.saving)
        broken = false
        model.retry(Failure.SavePreferences)
        runCurrent()
        assertEquals(Appearance.Dark, model.state.value.appearance)
        assertTrue(model.state.value.failures.isEmpty())
    }

    @Test fun databaseAndSpaceFailuresRecoverIndependently() = runTest {
        broken = true
        val space = storage { if (broken) throw IOException() else 123L }
        val model = AppModel(preferences, data, space, Diagnostics(events::add))
        model.startDetails()
        mode.value = Appearance.Light
        runCurrent()
        assertEquals(Appearance.Light, model.state.value.appearance)
        assertEquals(setOf(Failure.ReadDatabase, Failure.ReadSpace), model.state.value.failures)
        broken = false
        model.retry(Failure.ReadSpace)
        runCurrent()
        assertEquals(123L, model.state.value.freeBytes)
        assertEquals(setOf(Failure.ReadDatabase), model.state.value.failures)
        model.retry(Failure.ReadDatabase)
        runCurrent()
        assertEquals(3, model.state.value.scriptCount)
        assertTrue(model.state.value.failures.isEmpty())
    }

    @Test fun cancelledReadDoesNotReportFailure() = runTest {
        val model = AppModel(preferences, data, storage { awaitCancellation() }, Diagnostics(events::add))
        model.refreshSpace()
        runCurrent()
        model.refreshSpace()
        runCurrent()
        assertTrue(events.isEmpty())
    }

    @Test fun homeDoesNotOpenTheDatabaseOrReadSpace() = runTest {
        broken = true
        val model = AppModel(preferences, data, storage { throw IOException() }, Diagnostics(events::add))
        runCurrent()
        assertTrue(model.state.value.themeReady)
        assertNull(model.state.value.scriptCount)
        assertNull(model.state.value.freeBytes)
        assertTrue(events.isEmpty())
    }

    @Test fun stalledThemeCannotBlockNavigationForever() = runTest {
        val slow = object : Preferences by preferences {
            override val theme = flow<ThemePreference> { awaitCancellation() }
        }
        val model = AppModel(slow, data, storage { 0 }, Diagnostics(events::add))
        runCurrent()
        assertFalse(model.state.value.themeReady)
        advanceTimeBy(751)
        assertTrue(model.state.value.themeReady)
    }
}
