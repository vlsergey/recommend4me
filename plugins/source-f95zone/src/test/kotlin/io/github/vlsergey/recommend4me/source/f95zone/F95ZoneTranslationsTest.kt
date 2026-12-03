package io.github.vlsergey.recommend4me.source.f95zone

import io.github.vlsergey.recommend4me.i18n.Translations
import kotlin.test.Test
import kotlin.test.assertEquals
import org.springframework.web.client.RestClient

/** The source carries its words in every language of the interface, every key it needs. */
class F95ZoneTranslationsTest {
    @Test
    fun `the words of the source are complete`() {
        assertEquals(emptyList(), Translations.problems(F95Zone(RestClient.create())))
    }
}
