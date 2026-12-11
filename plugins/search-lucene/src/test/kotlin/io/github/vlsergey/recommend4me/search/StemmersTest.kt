package io.github.vlsergey.recommend4me.search

import io.github.vlsergey.recommend4me.item.ItemKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.apache.lucene.analysis.tokenattributes.CharTermAttribute
import org.apache.lucene.analysis.tokenattributes.PayloadAttribute

class StemmersTest {

    /**
     * The words of [text] as the [language]'s analyzer gives them, each with whether it is marked written with a
     * capital.
     */
    private fun words(language: String, text: String): List<Pair<String, Boolean>> =
        Stemmers.analyzer(language).tokenStream("t", text).use { stream ->
            val term = stream.addAttribute(CharTermAttribute::class.java)
            val payload = stream.addAttribute(PayloadAttribute::class.java)
            val out = ArrayList<Pair<String, Boolean>>()
            stream.reset()
            while (stream.incrementToken()) out += term.toString() to (payload.payload == Stemmers.CAPITAL)
            stream.end()
            out
        }

    @Test
    fun `every language's stemmer reads a text, and a language of none is read as English`() {
        Stemmers.languages.forEach { language ->
            assertTrue(words(language, "Words of a text, read").isNotEmpty(), language)
        }
        assertEquals("en", Stemmers.of("zh"))
        assertEquals("en", Stemmers.of(null))
        assertEquals("no", Stemmers.of("nb"))
    }

    @Test
    fun `every language tells its function words, Yiddish none`() {
        Stemmers.languages
            .filter { it != "yi" }
            .forEach { language ->
                assertTrue(!Stemmers.stopWords(language).isEmpty(), language)
            }
        assertTrue(Stemmers.stopWords("yi").isEmpty())
        assertTrue(Stemmers.stopWords("ru").contains("и"))
        assertTrue(Stemmers.stopWords("zh").contains("the"), "a language of none read as English")
    }

    @Test
    fun `a word is stemmed by its language, its capital kept beside it`() {
        assertEquals(listOf("дракон" to true, "дракон" to false, "елк" to false), words("ru", "Драконы драконов ёлки"))
        assertEquals(listOf("steal" to true, "steal" to false, "dragon" to false), words("en", "Stolen steals dragons"))
        assertEquals(words("de", "Häuser").single().first, words("de", "Haus").single().first)
    }

    @Test
    fun `the whole text of a work tells its language, a short one nothing, its texts read as the work's`() {
        val russian =
            "Дракон прилетел в деревню на рассвете, и жители проснулись от его рёва. Старый кузнец вышел первым, " +
                "держа в руках молот, а за ним потянулись остальные. "
        val more =
            "Никто не знал, чего хочет зверь, но все понимали, что " +
                "сегодня всё изменится навсегда, и прежняя жизнь уже не вернётся, как бы они ни старались её удержать."
        fun work(vararg texts: String) =
            SearchDocument(
                ItemKey("test", 1),
                listOf(SearchField("title", "title", 1f, listOf("The Dragon"), naming = true)) +
                    texts.mapIndexed { n, text -> SearchField("part:$n", "part", 1f, listOf(text), language = "en") },
                "en",
            )
        // Two chapters, neither long enough alone: told of both
        val long = work(russian, more)
        assertEquals("ru", TextLanguages.ofWork(long))
        assertEquals("ru", TextLanguages.of(long.fields[1], long, TextLanguages.ofWork(long)))
        val short = work("Дракон и кузнец")
        assertEquals(null, TextLanguages.ofWork(short))
        assertEquals("en", TextLanguages.of(short.fields[1], short, null))
    }

    @Test
    fun `a line is read as the interface's language, unless written in letters of another script`() {
        assertEquals("ru", LineLanguages.of("драконы", "ru"))
        assertEquals("en", LineLanguages.of("mermaids", "ru"))
        assertEquals("ru", LineLanguages.of("драконы", "en"))
        assertEquals("en", LineLanguages.of("mermaids", "en"))
        assertEquals("sr", LineLanguages.of("zmajevi", "sr"))
        assertEquals("sr", LineLanguages.of("змајеви", "sr"))
        assertEquals("ru", LineLanguages.of("2024", "ru"))
    }
}
