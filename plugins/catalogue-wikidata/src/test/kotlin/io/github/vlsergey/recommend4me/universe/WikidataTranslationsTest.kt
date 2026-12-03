package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.i18n.Translations
import kotlin.test.Test
import kotlin.test.assertEquals
import org.springframework.beans.factory.support.DefaultListableBeanFactory
import org.springframework.web.client.RestClient
import tools.jackson.databind.json.JsonMapper

/**
 * The catalogue started as the application starts it — of an application that gives its plugins no client of the sites,
 * asking Wikidata by its own — carries its title in every language of the interface.
 */
class WikidataTranslationsTest {
    @Test
    fun `the title of the catalogue is in every language`() {
        val none = DefaultListableBeanFactory().getBeanProvider(RestClient.Builder::class.java)
        val catalogue = WikidataAutoConfiguration().wikidataCatalogue(JsonMapper.builder().build(), none)
        assertEquals(emptyList(), Translations.titleProblems(catalogue.id, javaClass.classLoader))
    }
}
