package io.github.vlsergey.recommend4me.scenario.item

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.i18n.I18nKeys
import io.github.vlsergey.recommend4me.i18n.TranslationsController
import io.github.vlsergey.recommend4me.item.FiltersController
import kotlin.test.assertEquals
import tools.jackson.databind.json.JsonMapper

/** The filters of the list of a content type as the user reads them: their names and the name of the works of none. */
class FilterSteps(private val filters: FiltersController, private val translations: TranslationsController) {

    /** The word of the qualified key [key] ("<namespace>:<key>") in [language], as the interface reads it. */
    private fun word(key: String, language: String): String? {
        val words = translations.translations(key.substringBefore(':'), language).body ?: return null
        return JsonMapper.builder().build().readTree(words).get(key.substringAfter(':'))?.asString()
    }

    @Then("the list of the {string} filters by the {string}, the works of none of it named {string} in {string}")
    fun noneNamed(type: String, label: String, none: String, language: String) {
        val filter = filters.listFacets(type).body!!.single { word(it.labelKey, language) == label }
        assertEquals(none, filter.noneLabelKey?.let { word(it, language) }, "$filter")
    }

    /** A standard filter of the list by its key, labelled in the standard namespace, its works of none by a site's. */
    @Then("the list of the {string} filters by the standard {string}, none of it named {string} in {string}")
    fun standardNoneNamed(type: String, facet: String, none: String, language: String) {
        val filter = filters.listFacets(type).body!!.single { it.id == facet }
        assertEquals("${I18nKeys.STANDARD}:facet.$facet", filter.labelKey)
        assertEquals(none, filter.noneLabelKey?.let { word(it, language) }, "$filter")
    }
}
