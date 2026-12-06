package io.github.vlsergey.recommend4me.scenario.i18n

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.contenttype.TypesController
import io.github.vlsergey.recommend4me.i18n.TranslationsController
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The server words nothing: a content type and its sources are told by the keys of their words, a source's own things
 * by the keys of its namespace, the standard ones of the standard; the words of a source's namespace are its plugin's,
 * laid out as they are, none of no plugin or language.
 */
class WordingSteps(private val types: TypesController, private val translations: TranslationsController) {
    private fun sourceOf(source: String) = types.listTypes().body!!.flatMap { it.sources }.single { it.id == source }

    @Then("the field {string} of {string} is told by the key {string}")
    fun field(facet: String, source: String, key: String) =
        assertEquals(key, sourceOf(source).facets.single { it.key == facet }.labelKey)

    @Then("the number of {string} is told by the key {string}, its text by {string}")
    fun numberAndText(source: String, number: String, text: String) {
        val told = sourceOf(source)
        assertEquals(number to text, told.numbers.single().labelKey to told.texts.single().labelKey)
    }

    /** The words of the namespace in the language, as the plugin lays them out: the [key] worded [word] among them. */
    @Then("the words of {string} in {string} are its plugin's file, wording {string} as {string}")
    fun words(namespace: String, language: String, key: String, word: String) {
        val words = translations.translations(namespace, language)
        assertEquals(200, words.statusCode.value())
        assertEquals("application/json;charset=UTF-8", words.headers.contentType.toString())
        assertTrue("\"$key\": \"$word\"" in String(words.body!!, Charsets.UTF_8))
    }

    /** No words of the namespace — of no plugin, a path, or of no language of it. */
    @Then("there are no words of {string} in {string}")
    fun none(namespace: String, language: String) =
        assertNotFound(Refusal.NO_SUCH_LANGUAGE) { translations.translations(namespace, language) }
}
