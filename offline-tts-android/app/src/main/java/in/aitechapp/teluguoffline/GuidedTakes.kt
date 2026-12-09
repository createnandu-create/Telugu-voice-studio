package `in`.aitechapp.teluguoffline

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile

/** Each accepted take is atomically published; an unfinished or rejected line stays in memory. */
internal class GuidedTakes(private val context: Context, name: String, label: String, minutes: Int, sessionId: String) {
    private val folder = File(context.filesDir, "guided-reading").apply { mkdirs() }
    private val journal = File(folder, "session.json")
    private val meta = if (journal.exists()) JSONObject(FileIntegrity.read(journal)) else JSONObject()
        .put("id", sessionId).put("name", name).put("label", label)
        .put("minutes", RecordingClock.minutes(minutes)).also { FileIntegrity.write(journal, it.toString()) }
    val limit = meta.getInt("minutes")
    val name: String = meta.getString("name")
    val id: String = meta.getString("id")
    var usedMs = meta.optLong("elapsed")
    val lines = GuidedScript.lines(context.assets.open("guided-reading-te.txt").bufferedReader().use { it.readLines() }, limit)
    private fun part(index: Int) = File(folder, "line-$index.wav")
    var count = 0
        private set

    init { while (part(count).isFile) count++ }

    fun checkpoint(ms: Long) {
        usedMs = ms
        FileIntegrity.write(journal, meta.put("elapsed", ms).toString())
    }

    fun consider(heard: String, pcm: FloatArray): Boolean {
        if (count >= lines.size || !GuidedScript.matches(lines[count], heard)) return false
        PcmWave.write(part(count), pcm, 24000)
        count++
        return true
    }

    fun finish() {
        if (count > 0) {
            val library = VoiceProfiles(context)
            val id = meta.getString("id")
            val raw = File(library.root(), "$id-capture.wav")
            val stage = File(folder, "joined.wav")
            RandomAccessFile(stage, "rw").use { dest ->
                dest.setLength(0)
                PcmWave.header(dest, 0, 24000)
                val buf = ByteArray(32768)
                repeat(count) { i ->
                    val f = part(i)
                    PcmWave.validate(f)
                    RandomAccessFile(f, "r").use { input ->
                        input.seek(44)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            dest.write(buf, 0, n)
                        }
                    }
                }
                PcmWave.header(dest, dest.length() - 44, 24000)
                dest.fd.sync()
            }
            FileIntegrity.promote(stage, raw)
            RecordingCleanup.save(raw, library.wave(id))
            library.save(id, name, meta.getString("label"), "$count verified script lines · guided reading", false)
        }
        // Publish the profile before retiring its recovery journal.
        val retired = File(folder.parentFile, "guided-saved-" + meta.getString("id"))
        FileIntegrity.promote(folder, retired)
        retired.deleteRecursively()
    }
}
