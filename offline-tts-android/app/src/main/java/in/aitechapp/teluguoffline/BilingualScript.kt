package `in`.aitechapp.teluguoffline

import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import java.text.BreakIterator
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal object BilingualScript {
    fun unsupportedLine(text: String): String? = text.lineSequence().firstOrNull { line ->
        line.codePoints().anyMatch { Character.isLetter(it) && Character.UnicodeScript.of(it) != Character.UnicodeScript.LATIN }
    }?.trim()

    fun hasTelugu(text: String) = text.any { it in '\u0c00'..'\u0c7f' && it.isLetter() }

    // Submit complete sentences independently. Pass through English-only text and original spacing.
    suspend fun translate(text: String, render: suspend (String) -> String): String {
        val sentences = BreakIterator.getSentenceInstance(Locale("te"))
        return buildString {
            for ((index, line) in text.split('\n').withIndex()) {
                if (index > 0) append('\n')
                sentences.setText(line)
                var start = sentences.first()
                var end = sentences.next()
                while (end != BreakIterator.DONE) {
                    currentCoroutineContext().ensureActive()
                    val span = line.substring(start, end)
                    if (hasTelugu(span)) {
                        val words = span.trim()
                        require(words.length <= 4000) { "Add a sentence break to the line longer than 4,000 characters." }
                        val result = render(words).trim()
                        require(result.isNotEmpty()) { "A sentence returned empty. Retry the translation." }
                        append(span.takeWhile(Char::isWhitespace)).append(result).append(span.takeLastWhile(Char::isWhitespace))
                    } else append(span)
                    start = end
                    end = sentences.next()
                }
            }
        }
    }
}

internal object OfflineEnglishTranslation {
    private val model get() = TranslateRemoteModel.Builder(TranslateLanguage.TELUGU).build()

    suspend fun installed(): Boolean = RemoteModelManager.getInstance().isModelDownloaded(model).resultOnCompletion()

    suspend fun draft(text: String, allowDownload: Boolean, translating: () -> Unit): String {
        val options = TranslatorOptions.Builder().setSourceLanguage(TranslateLanguage.TELUGU)
            .setTargetLanguage(TranslateLanguage.ENGLISH).build()
        val client = Translation.getClient(options)
        try {
            if (allowDownload) client.downloadModelIfNeeded(DownloadConditions.Builder().build()).resultOnCompletion()
            currentCoroutineContext().ensureActive()
            translating()
            return BilingualScript.translate(text) { client.translate(it).resultOnCompletion() }
        } finally {
            client.close()
        }
    }

    private suspend fun <T> Task<T>.resultOnCompletion(): T = suspendCoroutine { continuation ->
        addOnCompleteListener { task ->
            if (task.isSuccessful) continuation.resume(task.result)
            else continuation.resumeWithException(task.exception ?: IllegalStateException("Translation interrupted."))
        }
    }
}
