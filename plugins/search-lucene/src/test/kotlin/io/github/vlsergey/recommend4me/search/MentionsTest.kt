package io.github.vlsergey.recommend4me.search

import io.github.vlsergey.recommend4me.item.ItemKey
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class MentionsTest {

    private val names =
        mapOf(
            "harry" to listOf("Гарри Поттер", "Harry Potter"),
            "ron" to listOf("Рон Уизли"),
            "ginny" to listOf("Джинни Уизли"),
            "captain" to listOf("Captain"),
        )

    private fun doc(
        id: Long,
        language: String,
        vararg texts: String,
        tags: List<String> = emptyList(),
        given: List<String> = emptyList(),
    ) =
        SearchDocument(
            ItemKey("test", id),
            listOf(SearchField("title", "title", 1f, listOf("Title $id"), naming = true)) +
                texts.mapIndexed { i, t ->
                    SearchField("part:$i", "part", 0.5f, listOf(t), group = "parts", counted = true)
                } +
                listOfNotNull(
                    tags
                        .takeIf { it.isNotEmpty() }
                        ?.let { SearchField("facet.tag", "tag", 0.9f, it, list = true, counted = true) },
                    given
                        .takeIf { it.isNotEmpty() }
                        ?.let { SearchField("facet.tag", "tag", 0.9f, it, list = true, group = "facet.tag+given") },
                ),
            language,
        )

    private val documents =
        listOf(
            // Every form of a name; a word of a family names nobody; a name of one word only with a capital
            doc(
                1,
                "ru",
                "Гарри Поттера не было дома. Поттер вернулся к вечеру, и Гарри сел у огня. " +
                    "Рон Уизли пришёл позже. Уизли шумели.",
                "Джинни молчала. гарри — не имя здесь.",
            ),
            // English stemmed as English, the capital told apart; the site's tags count, the values given do not
            doc(
                2,
                "en",
                "The Captain waits. The captain of the guard does not.",
                tags = listOf("Harry Potter"),
                given = listOf("Ron Weasley", "Captain"),
            ),
            doc(3, "en", "Nobody is named here at all."),
        )

    @Test
    fun `the works' own words name the values by the rules of the names, counted of the index as of the texts`() {
        LuceneSearch(Files.createTempDirectory("search")).use { search ->
            search.rebuild("books", documents.asSequence())
            val counted = search.mentions("books", documents.map { it.key }, names)
            assertEquals(
                mapOf(
                    ItemKey("test", 1) to mapOf("harry" to 3, "ron" to 1, "ginny" to 1),
                    ItemKey("test", 2) to mapOf("captain" to 1, "harry" to 1),
                ),
                counted,
            )
            assertEquals(
                mapOf(ItemKey("test", 2) to mapOf("captain" to 1, "harry" to 1)),
                search.mentions("books", listOf(ItemKey("test", 2), ItemKey("test", 3)), names),
            )
            // What is counted is what is shown: the places of a value of a work read of its texts again
            documents.forEach { doc ->
                names.keys.forEach { value ->
                    val places = search.places(doc, names, listOf(value)).sumOf { it.ranges.size }
                    assertEquals(counted[doc.key]?.get(value) ?: 0, places, "${doc.key} $value")
                }
            }
            val harry = search.places(documents[0], names, listOf("harry"))
            assertEquals(
                listOf("Гарри Поттера", "Поттер", "Гарри"),
                harry.flatMap { p -> p.ranges.map { p.text.substring(it) } },
            )
        }
    }

    private val potter =
        mapOf(
            "harry" to listOf("Гарри Поттер", "Harry Potter"),
            "hermione" to listOf("Гермиона Грейнджер", "Hermione Granger"),
            "james" to listOf("Джеймс Поттер"),
            "ron" to listOf("Рон Уизли"),
            "ginny" to listOf("Джинни Уизли", "Джиневра Уизли"),
            "c3po" to listOf("Си-Три-Пи-О"),
            "saw" to listOf("Со Геррера"),
            "rick" to listOf("Рик Джонс", "Нова"),
        )

    @Test
    fun `the rules of the names, a family name and a function word naming nobody, a word alone only with a capital`() {
        val docs =
            listOf(
                doc(14, "ru", "Гарри посмотрел на Гермиону. Гермионы не было. Гарри Поттер ушёл к Джинни."),
                doc(15, "ru", "Поттер и Уизли вошли. Джеймс Поттер остался."),
                doc(16, "ru", "Пришёл со мной о чём-то. Со Геррера и Пи. пи равно трём."),
                doc(17, "ru", "Однако новый мир — новые правила. Нова улетел."),
            )
        LuceneSearch(Files.createTempDirectory("search")).use { search ->
            search.rebuild("books", docs.asSequence())
            val counted = search.mentions("books", docs.map { it.key }, potter)
            assertEquals(mapOf("harry" to 2, "hermione" to 2, "ginny" to 1), counted[ItemKey("test", 14)])
            assertEquals(mapOf("james" to 1), counted[ItemKey("test", 15)])
            assertEquals(mapOf("saw" to 1, "c3po" to 1), counted[ItemKey("test", 16)])
            assertEquals(mapOf("rick" to 1), counted[ItemKey("test", 17)])
        }
    }

    @Test
    fun `several askings at once count as each asked apart, every work by its own names`() {
        val docs =
            listOf(
                doc(11, "ru", "Гарри посмотрел на Гермиону. Поттер ушёл.\nРон и Гермиона спорили."),
                doc(12, "ru", "Поттер и Уизли вошли. Джеймс Поттер остался с Гарри."),
                doc(13, "en", "Harry Potter met Hermione Granger.\nThe Captain waits."),
            ) + documents
        // Without Harry "Поттер" is James's alone: the names of an asking are its own, a word of them not shared with
        // another
        val asked =
            listOf(
                NamesAsked(listOf(ItemKey("test", 11), ItemKey("test", 13)), potter),
                NamesAsked(listOf(ItemKey("test", 12), ItemKey("test", 11)), potter - "harry"),
                NamesAsked(docs.map { it.key }, names),
                NamesAsked(listOf(ItemKey("test", 12)), emptyMap()),
            )
        LuceneSearch(Files.createTempDirectory("search")).use { search ->
            search.rebuild("books", docs.asSequence())
            assertEquals(asked.map { search.mentions("books", it.items, it.names) }, search.mentions("books", asked))
            assertEquals(asked.map { search.together("books", it.items, it.names) }, search.together("books", asked))
            assertEquals(mapOf("james" to 2), search.mentions("books", asked)[1][ItemKey("test", 12)])
        }
    }

    @Test
    fun `an asking of names but some values counts as those names alone, the names read once for every asking`() {
        val docs =
            listOf(
                doc(11, "ru", "Гарри посмотрел на Гермиону. Поттер ушёл.\nРон и Гермиона спорили."),
                doc(12, "ru", "Поттер и Уизли вошли. Джеймс Поттер остался с Гарри. Джинни и Рон."),
                doc(13, "en", "Harry Potter met Hermione Granger.\nThe Captain waits."),
            ) + documents
        val keys = listOf(11L, 12L, 13L, 1L, 2L, 3L).map { ItemKey("test", it) }
        // One map of names, every asking leaving out its own: as many askings as works, each of its own few
        val withouts =
            listOf(
                emptySet(),
                setOf("harry"),
                setOf("ron", "ginny"),
                setOf("hermione", "james"),
                potter.keys - "ron",
                potter.keys,
            )
        val asked = withouts.mapIndexed { i, out ->
            NamesAsked(listOf(keys[i], keys[(i + 1) % keys.size]), potter, out)
        }
        val apart = withouts.mapIndexed { i, out ->
            NamesAsked(listOf(keys[i], keys[(i + 1) % keys.size]), potter - out)
        }
        LuceneSearch(Files.createTempDirectory("search")).use { search ->
            search.rebuild("books", docs.asSequence())
            assertEquals(search.mentions("books", apart), search.mentions("books", asked))
            assertEquals(search.together("books", apart), search.together("books", asked))
            assertEquals(apart.map { search.mentions("books", it.items, it.names) }, search.mentions("books", asked))
            // Without Harry "Поттер" is James's alone
            assertEquals(
                mapOf("james" to 2, "ron" to 1, "ginny" to 1),
                search.mentions("books", asked)[1][ItemKey("test", 12)],
            )
        }
    }

    @Test
    fun `two named in one paragraph are together, counted of the index as quoted of the texts`() {
        val text =
            "Гарри поцеловал Гермиону.\n\nРон ел.\nГермиона и Рон спорили. И снова Гермиона и Рон.\nРон и Гермиона ушли."
        val docs = listOf(doc(21, "ru", text), doc(22, "ru", "Гермиона.", "Рон."))
        LuceneSearch(Files.createTempDirectory("search")).use { search ->
            search.rebuild("books", docs.asSequence())
            val together = search.together("books", docs.map { it.key }, potter)
            // Once a paragraph naming both, however often it names them
            assertEquals(
                mapOf(("harry" to "hermione") to 1, ("hermione" to "ron") to 2),
                together[ItemKey("test", 21)],
            )
            // Two texts are never one paragraph
            assertEquals(null, together[ItemKey("test", 22)])
            val quoted = search.placesTogether(docs[0], potter, "hermione", "ron").single()
            assertEquals(
                listOf("Гермиона", "Рон", "Гермиона", "Рон", "Рон", "Гермиона"),
                quoted.ranges.map { quoted.text.substring(it) },
            )
        }
    }
}
