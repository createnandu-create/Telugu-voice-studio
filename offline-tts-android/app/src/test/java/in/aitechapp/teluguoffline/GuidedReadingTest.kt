package `in`.aitechapp.teluguoffline

import android.app.Application
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class GuidedReadingTest {
    @Test fun requiresEveryWordInOrderAndSavesOnlyAcceptedAudioAfterReopen() {
        val app: Application = RuntimeEnvironment.getApplication()
        val session = GuidedTakes(app, "Reader", "Custom", 20, "session-one")
        val first = FloatArray(24000) { .1f }
        val second = FloatArray(48000) { -.12f }
        assertFalse(session.consider("ఏఐ టెక్ యాప్", first))
        assertTrue(session.consider("hi everyone", first))
        for (wrong in listOf("ఏఐ టెక్ యాప్", "welcome to ai tech app", "ai tech app welcome back to",
                "welcome back to ai tech", "welcome back back to ai tech app", "")) {
            assertFalse(session.consider(wrong, second))
            assertEquals(1, session.count)
        }
        val resumed = GuidedTakes(app, "Reader", "Custom", 3, "session-one")
        assertEquals(20, resumed.limit)
        assertTrue(resumed.consider("Welcome back to AiTechApp!", second))
        resumed.finish()
        val library = VoiceProfiles(app)
        val profile = library.list().single()
        assertEquals("Reader", profile.getString("name"))
        assertEquals(3000, profile.getLong("durationMs"))
        val raw = File(library.root(), profile.getString("id") + "-capture.wav")
        assertEquals(144000, PcmWave.validate(raw))
        assertTrue(OpenVoiceEngine.read(raw)[24000] < -.11f)
    }

    @Test fun speechCheckerSpacingDoesNotRelaxWordOrder() {
        assertTrue(GuidedScript.matches("హాయ్ ఎవ్రీవన్!", "హాయ్ ఎవ్రి వన్"))
        val welcome = "వెల్కమ్ బ్యాక్ టు ఏఐ టెక్ యాప్!"
        assertTrue(GuidedScript.matches(welcome, "వెల్కం బ్యాక్ టు ఏఐటెక్ యాప్"))
        assertFalse(GuidedScript.matches(welcome, "ఏటెక్ యాప్"))
        assertFalse(GuidedScript.matches(welcome, "ఏయటెక్ యాప్ వెల్కం బ్యాక్ టు"))
    }

    @Test fun allDurationsHaveTheChannelOpeningAndEnoughScript() {
        val app: Application = RuntimeEnvironment.getApplication()
        val topics = app.assets.open("guided-reading-te.txt").bufferedReader().use { it.readLines() }
        for (minutes in listOf(3, 10, 15, 20)) {
            val lines = GuidedScript.lines(topics, minutes)
            assertEquals("హాయ్ ఎవ్రీవన్!", lines.first())
            assertTrue(lines.joinToString(" ").split(" ").size >= 100 * minutes)
            assertTrue(lines.any { it.contains("పిక్సెల్") })
        }
    }

    @Test fun calibrationExistsForAllSelectableNarrators() {
        val app: Application = RuntimeEnvironment.getApplication()
        val digests = ModelCatalog.VOICES.indices.map {
            val file = CloneProfiles.baseReference(app, it)
            assertTrue(PcmWave.validate(file) > 22050 * 2)
            FileIntegrity.sha256(file)
        }
        assertEquals(digests.size, digests.toSet().size)
    }

    @Test fun shortensDeepSilenceButKeepsQuietSpeech() {
        val app: Application = RuntimeEnvironment.getApplication()
        val f = File(app.cacheDir, "gap.wav")
        val pcm = FloatArray(5 * 24000) { if (it < 24000 || it >= 4 * 24000) .002f else 0f }
        PcmWave.write(f, pcm, 24000)
        ReferencePauses.shorten(f, AtomicBoolean())
        assertEquals(2.5 * 24000 * 2, PcmWave.validate(f).toDouble(), 0.0)
    }
}
