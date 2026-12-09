package `in`.aitechapp.teluguoffline

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import java.io.Closeable
import kotlin.math.*

/** One microphone, shared frame-for-frame by metering, verification and reference capture. */
@SuppressLint("MissingPermission")
internal class GuidedMic : Closeable {
    private val mic = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE,
        AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
        maxOf(9600, AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)))
    private val effects = buildList {
        runCatching { if (NoiseSuppressor.isAvailable()) NoiseSuppressor.create(mic.audioSessionId)?.let { add(it) } }
        runCatching { if (AcousticEchoCanceler.isAvailable()) AcousticEchoCanceler.create(mic.audioSessionId)?.let { add(it) } }
    }.onEach { runCatching { it.enabled = true } }

    fun take(checkNow: () -> Boolean, frame: (Int, Float) -> Boolean): FloatArray? {
        val input = ShortArray(480)
        val lead = ShortArray(10 * input.size)
        val take = ShortArray(14 * RATE)
        var head = 0
        var used = 0
        var quiet = 0
        var noise = .0015
        mic.startRecording()
        try {
            check(mic.recordingState == AudioRecord.RECORDSTATE_RECORDING) { "Microphone could not start." }
            while (used < take.size - input.size) {
                val n = mic.read(input, 0, input.size)
                check(n > 0) { "Microphone interrupted. Resume this line." }
                val rms = sqrt((0 until n).sumOf { input[it].toDouble() * input[it] } / n) / 32768.0
                if (!frame(n, rms.toFloat())) return null
                val speech = rms > maxOf(.0025, noise * 2.8)
                if (used == 0 && !speech) {
                    for (i in 0 until n) { lead[head] = input[i]; head = (head + 1) % lead.size }
                    noise = (.98 * noise + .02 * rms).coerceIn(.0004, .012)
                    continue
                }
                if (used == 0) {
                    for (i in lead.indices) take[i] = lead[(head + i) % lead.size]
                    used = lead.size
                }
                input.copyInto(take, used, 0, n)
                used += n
                quiet = if (speech) 0 else quiet + n
                if (quiet >= RATE * 9 / 10 || checkNow()) break
            }
        } finally { mic.stop() }
        // Keep 200 ms of trailing context. Rejecting a partial line is the recognizer's decision.
        return FloatArray(used - maxOf(0, quiet - RATE / 5)) { take[it] / 32768f }
    }

    override fun close() { effects.forEach { it.release() }; mic.release() }
    companion object { const val RATE = 24000 }
}
