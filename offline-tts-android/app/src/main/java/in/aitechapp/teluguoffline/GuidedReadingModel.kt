package `in`.aitechapp.teluguoffline

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.sqrt

internal data class ReadingState(val lines: List<String> = emptyList(), val index: Int = 0,
    val minutes: Int = 3, val elapsed: Long = 0, val level: Float = 0f, val live: Boolean = false,
    val running: Boolean = false, val saving: Boolean = false, val done: Boolean = false,
    val message: String = "Preparing script…", val heard: String = "")

internal class GuidedReadingModel(private val app: Application) : AndroidViewModel(app) {
    val state = MutableStateFlow(ReadingState())
    private val worker = Executors.newSingleThreadExecutor()
    private var takes: GuidedTakes? = null
    private val pause = AtomicBoolean(false)
    private val saving = AtomicBoolean(false)
    private val endpoint = AtomicBoolean(false)
    fun checkLine() { if (state.value.live) endpoint.set(true) }
    private var initialized = false
    private var micFrames = 0L

    fun open(name: String, label: String, minutes: Int, sessionId: String) {
        if (initialized) return
        initialized = true
        worker.execute {
            try {
                var session = GuidedTakes(app, name, label, minutes, sessionId)
                if (session.id != sessionId) {
                    // Finish an interrupted speaker’s reference before opening a new consented session.
                    session.finish()
                    session = GuidedTakes(app, name, label, minutes, sessionId)
                }
                takes = session
                micFrames = session.usedMs * 24
                state.value = ReadingState(session.lines, session.count, session.limit, session.usedMs,
                    message = "Ready · " + session.name)
            } catch (e: Exception) { error(e) }
        }
    }

    fun listen() {
        if (state.value.running || state.value.saving || state.value.lines.isEmpty()) return
        pause.set(false)
        state.update { it.copy(running = true, message = "Opening offline speech check…") }
        worker.execute {
            val session = takes ?: return@execute
            try {
                val pack = AlternativePack.pronunciation(VoiceModelStore(app).root)
                check(pack.ready()) { "Install the offline pronunciation check in Voices." }
                PronunciationCheck(pack.root, pause).use { asr ->
                    GuidedMic().use { mic ->
                        val limit = session.limit * 60L * GuidedMic.RATE
                        while (!pause.get() && micFrames < limit && session.count < session.lines.size) {
                            endpoint.set(false)
                            state.update { it.copy(live = true, index = session.count,
                                message = if (it.heard.isEmpty()) "Read the current line, then pause." else "Read the current line again.") }
                            val audio = mic.take(endpoint::get) { n, rms ->
                                micFrames += n
                                if (micFrames / 2400 != (micFrames - n) / 2400)
                                    state.update { it.copy(elapsed = micFrames / 24, level = sqrt(rms * 6).coerceIn(0f, 1f)) }
                                !pause.get() && micFrames < limit
                            } ?: break
                            if (pause.get()) break
                            state.update { it.copy(live = false, level = 0f, message = "Checking the complete line…") }
                            val heard = asr.recognize(audio, GuidedMic.RATE)
                            if (pause.get()) break
                            val ok = session.consider(heard, audio)
                            session.checkpoint(micFrames / 24)
                            state.update { it.copy(index = session.count, heard = if (ok) "" else heard.ifBlank { "No words recognized" }) }
                        }
                    }
                }
                if (!pause.get() && !saving.get()) save()
            } catch (e: Exception) { if (!pause.get()) error(e) }
            catch (e: LinkageError) { error(e) }
            finally {
                runCatching { session.checkpoint(micFrames / 24) }.onFailure { error(it) }
                state.update { it.copy(running = false, live = false, level = 0f) }
            }
        }
    }

    fun pause() {
        pause.set(true)
        if (state.value.running) state.update { it.copy(message = "Paused · accepted lines are kept") }
    }

    fun save() {
        if (!saving.compareAndSet(false, true)) return
        pause.set(true)
        state.update { it.copy(saving = true, message = "Saving verified lines…") }
        worker.execute {
            try {
                takes?.finish()
                state.update { it.copy(done = true) }
            } catch (e: Exception) { saving.set(false); error(e); state.update { it.copy(saving = false) } }
        }
    }

    private fun error(e: Throwable) { state.update { it.copy(message = e.message ?: "Could not complete the recording") } }
    override fun onCleared() { pause.set(true); worker.shutdown() }
}
