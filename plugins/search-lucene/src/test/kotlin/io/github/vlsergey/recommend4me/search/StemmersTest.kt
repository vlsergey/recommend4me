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
    fun `a text is stemmed as its field says it is written, else as the work's description`() {
        val doc =
            SearchDocument(
                ItemKey("test", 1),
                listOf(
                    SearchField("annotation", "annotation", 1f, listOf("Дракон и кузнец"), language = "ru"),
                    SearchField("notes", "notes", 1f, listOf("Дракон и кузнец")),
                ),
                "en",
            )
        assertEquals("ru", TextLanguages.of(doc.fields[0], doc))
        assertEquals("en", TextLanguages.of(doc.fields[1], doc))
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
