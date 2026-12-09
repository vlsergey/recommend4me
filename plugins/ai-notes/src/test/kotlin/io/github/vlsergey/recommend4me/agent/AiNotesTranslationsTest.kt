package io.github.vlsergey.recommend4me.agent

import io.github.vlsergey.recommend4me.i18n.Translations
import kotlin.test.Test
import kotlin.test.assertEquals

/** The plugin carries its words in every language of the interface: its title and its tab's among them. */
class AiNotesTranslationsTest {
    @Test
    fun `the words of the notes are in every language`() {
        assertEquals(emptyList(), Translations.problems("ai-notes", setOf("title", "Tab.notes"), javaClass.classLoader))
    }
}
