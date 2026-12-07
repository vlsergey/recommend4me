package io.github.vlsergey.recommend4me.scenario.i18n

import io.cucumber.datatable.DataTable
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
    /**
     * The keys of the words the site is told by, a row its "field <key>", "number <key>" or "text <key>" and its key.
     */
    @Then("the site {string} is told by the keys:")
    fun keys(source: String, rows: DataTable) {
        val told = types.listTypes().body!!.flatMap { it.sources }.single { it.id == source }
        rows.asLists().forEach { (what, key) ->
            val (kind, of) = what!!.split(' ')
            val labelKey =
                when (kind) {
                    "field" -> told.facets.single { it.key == of }.labelKey
                    "number" -> told.numbers.single { it.key == of }.labelKey
                    "text" -> told.texts.single { it.key == of }.labelKey
                    else -> error("no \"$kind\" of a site")
                }
            assertEquals(key, labelKey, what)
        }
    }

    /**
     * The words of the namespaces in the languages, a row a "namespace", a "language" and its "words": "none" — of no
     * plugin, a path, or of no language of it —, or "<key>: <word>" among them, as the plugin lays them out.
     */
    @Then("the words of the namespaces are:")
    fun words(rows: DataTable) =
        rows.asMaps().forEach { row ->
            val (namespace, language) = row.getValue("namespace")!! to row.getValue("language")!!
            val said = row.getValue("words")!!
            if (said == "none") {
                assertNotFound(Refusal.NO_SUCH_LANGUAGE) { translations.translations(namespace, language) }
                return@forEach
            }
            val words = translations.translations(namespace, language)
            assertEquals(200, words.statusCode.value())
            assertEquals("application/json;charset=UTF-8", words.headers.contentType.toString())
            val (key, word) = said.split(": ")
            assertTrue("\"$key\": \"$word\"" in String(words.body!!, Charsets.UTF_8), "$row")
        }
}
