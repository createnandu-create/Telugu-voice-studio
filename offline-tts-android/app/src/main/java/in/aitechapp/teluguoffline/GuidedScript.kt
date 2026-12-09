package `in`.aitechapp.teluguoffline

import java.text.Normalizer
import java.util.Locale

internal object GuidedScript {
    private val aliases = mapOf(
        "hi" to "హాయ్", "హాయ్" to "హాయ్", "హాయ్‌" to "హాయ్",
        "everyone" to "ఎవ్రీవన్", "ఎవ్రివన్" to "ఎవ్రీవన్", "ఎవరివన్" to "ఎవ్రీవన్",
        "welcome" to "వెల్కమ్", "వెల్కం" to "వెల్కమ్",
        "back" to "బ్యాక్", "to" to "టు", "టూ" to "టు",
        "ai" to "ఏఐ", "tech" to "టెక్", "app" to "యాప్"
    )
    private fun words(s: String): List<String> {
        val clean = Normalizer.normalize(s, Normalizer.Form.NFC).lowercase(Locale.ROOT)
            .replace(Regex("[\u200B-\u200D\uFEFF]"), "")
            .replace(Regex("(?<![\\p{L}\\p{M}])(?:aitechapp|ఏఐటెక్|ఏ ఐ టెక్)(?![\\p{L}\\p{M}])")) {
                if (it.value == "aitechapp") "ai tech app" else "ఏఐ టెక్"
            }
        val joined = clean.replace(Regex("(?<![\\p{L}\\p{M}])ఎవ్ర[ిీ]\\s+వన్(?![\\p{L}\\p{M}])"), "ఎవ్రీవన్")
        return Regex("[\\p{L}\\p{M}\\p{N}]+").findAll(joined)
            .map { aliases[it.value] ?: it.value }.toList()
    }
    fun matches(line: String, heard: String): Boolean {
        val expected = words(line)
        return expected.isNotEmpty() && words(heard) == expected
    }

    fun lines(topics: List<String>, minutes: Int): List<String> {
        val out = mutableListOf("హాయ్ ఎవ్రీవన్!", "వెల్కమ్ బ్యాక్ టు ఏఐ టెక్ యాప్!")
        val questions = listOf("ఈ విషయంలో మనకు ముందుగా ఏం తెలియాలి?", "దీన్ని రోజూ ఎలా ఉపయోగిస్తాం?",
            "ఇక్కడ ఒక చిన్న తేడా గమనించారా?", "మొదటిసారి ప్రయత్నిస్తే ఎలా ఉంటుంది?",
            "ఈ పనిని మరింత సులభంగా చేయగలమా?", "మన అనుభవంలో ఇలాంటి ఉదాహరణ మరొకటి ఉందా?")
        val transitions = listOf("ఒకసారి ఆగి ఆలోచించండి.", "మీరు గమనించిన మార్పు ఏమిటి?",
            "ఇప్పుడు మీ మాటల్లో చెప్పి చూడండి.", "చిన్న వివరాలు కూడా గుర్తుంచుకోండి.",
            "ఈ చిట్కా మీకు ఎప్పుడు ఉపయోగపడుతుంది?", "ఇదే పద్ధతిని మరో సందర్భంలో ప్రయత్నించండి.")
        val sections = topics.filter { it.isNotBlank() }.map { it.split('|') }
        require(sections.isNotEmpty() && sections.all { it.size >= 4 })
        // Short standalone prompts suit a single breath. Budget by words, never cut a line.
        var count = out.sumOf { words(it).size }
        var i = 0
        while (count < minutes * 110) {
            val section = sections[i % sections.size]
            val cycle = i / sections.size
            val lines = if (cycle == 0) listOf(section[0], questions[i % questions.size]) +
                section.drop(1) + transitions[i % transitions.size]
            else listOf("మీకు గుర్తుందా? " + section[0], section[1],
                transitions[(i + cycle) % transitions.size], section.last())
            out.addAll(lines)
            count += lines.sumOf { words(it).size }
            i++
        }
        out.add("మళ్లీ కలుద్దాం. ధన్యవాదాలు!")
        return out
    }
}
