package `in`.aitechapp.teluguoffline

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class BilingualScriptTest {
    @Test fun translatesTeluguAndPreservesEnglishLinesAndSpacing() = runBlocking {
        val script = "No PC!\n  ఫోన్ మాత్రమే.  \n\nStart now.\n"
        val calls = mutableListOf<String>()
        val result = BilingualScript.translate(script) { calls += it; "Just a phone." }
        assertEquals(listOf("ఫోన్ మాత్రమే."), calls)
        assertEquals("No PC!\n  Just a phone.  \n\nStart now.\n", result)
        assertEquals("ఫోన్ మాత్రమే.", BilingualScript.unsupportedLine(script))
        assertNull(BilingualScript.unsupportedLine(result))
        assertFalse(BilingualScript.hasTelugu("नमस्ते"))
        assertNotNull(BilingualScript.unsupportedLine("नमस्ते"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun emptyTranslationDoesNotQueueAPartialScript() = runBlocking {
        BilingualScript.translate("ఫోన్ మాత్రమే.") { "" }
        Unit
    }
}
