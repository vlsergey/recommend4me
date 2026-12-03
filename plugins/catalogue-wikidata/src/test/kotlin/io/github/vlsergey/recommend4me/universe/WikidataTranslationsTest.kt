package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.i18n.Translations
import kotlin.test.Test
import kotlin.test.assertEquals
import org.springframework.web.client.RestClient

/** The catalogue started as the application starts it carries its title in every language of the interface. */
class WikidataTranslationsTest {
    @Test
    fun `the title of the catalogue is in every language`() {
        val catalogue = WikidataAutoConfiguration().wikidataCatalogue(RestClient.create())
        assertEquals(emptyList(), Translations.titleProblems(catalogue.id, javaClass.classLoader))
    }
}
