package app.cuelens

import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.cuelens.data.*
import app.cuelens.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

internal class PromptModel(
    private val dao: () -> ScriptDao,
    private val store: PromptStore,
) : ViewModel() {
    var loaded by mutableStateOf(false)
        private set
    var loading by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    var script by mutableStateOf(blank())
        private set
    val library = ScriptLibrary(dao)
    var notice by mutableIntStateOf(0)
    var busy by mutableStateOf(false)
        private set
    var words by mutableStateOf(ScriptWords(""))
        private set
    var dirty by mutableStateOf(false)
        private set
    var style by mutableStateOf(PromptStyle())
        private set
    var presets by mutableStateOf(emptyMap<Int, PromptStyle>())
        private set
    var reader by mutableStateOf(Reader(ReadingClock(0)))
        private set
    private val writes = Mutex()
    private var draftJob: Job? = null
    private var styleJob: Job? = null
    private var countJob: Job? = null

    private fun blank() = ScriptRow(UUID.randomUUID().toString(), "", "", 0)
    private fun guarded(task: suspend () -> Unit) = viewModelScope.launch {
        try {
            task()
        } catch (failure: Exception) {
            if (failure is CancellationException) throw failure
            failed = true
        }
    }

    fun open() {
        if (loading || loaded) return
        loading = true
        failed = false
        guarded {
            try {
                attach(library.current(store.selectedId()) ?: blank())
                loaded = true
                // Corrupt appearance data must not prevent access to script text.
                style = store.load(0) ?: PromptStyle()
                for (slot in 1..3) store.load(slot)?.let { presets = presets + (slot to it) }
            } finally {
                loading = false
            }
        }
    }


    private suspend fun attach(row: ScriptRow) {
        countJob?.cancel()
        val tokens = withContext(Dispatchers.Default) { ScriptWords(row.content) }
        val position = store.position(row)
        script = row
        words = tokens
        reader = Reader(ReadingClock(tokens.count, position))
        dirty = false
    }

    fun edit(title: String = script.title, content: String = script.content,
        info: Organization = script.organization) {
        val changed = script.content != content
        val now = System.currentTimeMillis()
        script = script.copy(title = title, content = content, organization = info.rebase(script.content, content),
            modifiedAtMillis = maxOf(now, script.modifiedAtMillis + 1), used = now)
        if (changed) {
            countJob?.cancel()
            fun reset(tokens: ScriptWords) {
                words = tokens
                reader = Reader(ReadingClock(tokens.count))
            }
            if (content.length <= 4096) reset(ScriptWords(content)) else {
                // Invalidate the previous timeline before a checkpoint can associate it
                // with this revision. Keep segmentation of long drafts off the UI thread.
                reset(ScriptWords(""))
                countJob = guarded {
                    delay(100)
                    reset(withContext(Dispatchers.Default) { ScriptWords(content) })
                }
            }
        }
        dirty = true
        draftJob?.cancel()
        draftJob = guarded { delay(450); flush() }
    }

    private suspend fun flush() {
        writes.withLock {
            val row = script
            if (dirty) {
                library.save(row)
                if (script == row) dirty = false
            }
            if (row == script && row.modifiedAtMillis > 0) store.checkpoint(row, reader.clock.position)
        }
    }

    fun checkpoint() {
        if (!loaded || loading) return
        guarded { flush() }
    }

    fun receive(snapshot: app.cuelens.connectivity.Snapshot, saved: () -> Unit) {
        if (!loaded || loading) return
        loading = true
        guarded {
            try {
                draftJob?.cancel()
                flush()
                val copy = library.create(snapshot.title, snapshot.body, Organization(chapters = snapshot.chapters))
                attach(copy)
                flush()
                configure(snapshot.style.copy(volume = style.volume, brightness = style.brightness), true)
                saved()
            } finally {
                loading = false
            }
        }
    }

    fun select(id: String?, remove: Boolean = false, duplicate: Boolean = false,
        imported: Pair<String, String>? = null, after: () -> Unit = {}) {
        if (loading) return
        loading = true
        guarded {
            try {
                draftJob?.cancel()
                flush()
                val row = when {
                    remove -> {
                        library.save(script.copy(deleted = System.currentTimeMillis()))
                        blank()
                    }
                    duplicate -> library.create(script.title.take(152) + " (copy)", script.content, script.organization)
                    imported != null -> library.create(imported.first, imported.second)
                    id != null -> library.open(id)
                    else -> blank()
                }
                attach(row)
                flush()
                after()
            } finally {
                loading = false
            }
        }
    }

    fun purge(id: String) = guarded {
        library.purge(id)
        store.forget(id)
    }

    fun used() {
        script = script.copy(used = System.currentTimeMillis())
        dirty = true
        checkpoint()
    }

    fun link(session: String) = guarded {
        val row = script
        flush()
        withContext(Dispatchers.IO) { dao().associate(SessionScript(session, row.id, row.modifiedAtMillis)) }
    }

    fun chapter(offset: Int) {
        reader.pause()
        val index = words.starts.indexOfFirst { it >= offset }
        reader.seek((if (index < 0) words.count else index).toDouble())
        checkpoint()
    }

    fun documents(export: Boolean = false, action: () -> Pair<String, String>?) {
        if (busy) return
        busy = true
        guarded {
            try {
                val result = withContext(Dispatchers.IO) { action() }
                if (result != null) select(null, imported = result)
                else notice = R.string.export_ok
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                notice = (error as? DocumentError)?.messageId ?:
                    if (export) R.string.export_error else R.string.import_error
            } finally {
                busy = false
            }
        }
    }

    fun configure(value: PromptStyle, immediate: Boolean = false) {
        style = value
        styleJob?.cancel()
        styleJob = guarded {
            if (!immediate) delay(350)
            store.save(0, value)
        }
    }

    fun savePreset(slot: Int) {
        val snapshot = style
        guarded {
            store.save(slot, snapshot)
            presets = presets + (slot to snapshot)
        }
    }

    fun retry() {
        failed = false
        if (!loaded) open() else {
            checkpoint()
            configure(style, immediate = true)
        }
    }
}

// Only the drawing layer observes the high-frequency fractional word value.
internal class Reader(val clock: ReadingClock) {
    var word by mutableDoubleStateOf(clock.position)
        private set
    var playing by mutableStateOf(false)
        private set
    var countdown by mutableIntStateOf(0)
        private set
    private var deadline = 0L
    private var stage = Stage.Idle
    private fun publish() {
        word = clock.position
        playing = clock.running
    }

    fun sync(next: Stage) {
        if (next == stage) return
        countdown = 0
        clock.recordingChanged(stage, next)
        stage = next
        publish()
    }

    fun pause() {
        countdown = 0
        clock.pause()
        publish()
    }

    fun toggle(seconds: Int) {
        if (playing || countdown > 0) return pause()
        if (stage != Stage.Idle && stage != Stage.Recording) return
        if (clock.progress >= 1f) seek(0.0)
        if (seconds > 0 && stage == Stage.Idle && word == 0.0) {
            countdown = seconds
            deadline = 0
        } else {
            clock.play()
            publish()
        }
    }

    fun seek(value: Double) {
        clock.seek(value)
        publish()
    }

    fun frame(nanos: Long, wpm: Int) {
        if (countdown > 0) {
            if (deadline == 0L) deadline = nanos + countdown * 1_000_000_000L
            countdown = ((deadline - nanos + 999_999_999L) / 1_000_000_000L).toInt().coerceAtLeast(0)
            if (countdown == 0) clock.play()
        }
        clock.tick(nanos, wpm)
        publish()
    }
}
