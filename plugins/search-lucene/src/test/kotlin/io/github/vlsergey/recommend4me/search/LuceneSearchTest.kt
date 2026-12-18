package io.github.vlsergey.recommend4me.search

import io.github.vlsergey.recommend4me.item.ItemKey
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LuceneSearchTest {

    private fun doc(id: Long, title: String, author: String, text: String, language: String = "en") =
        SearchDocument(
            ItemKey("test", id),
            listOf(
                SearchField("title", "Название", 1.0f, listOf(title), naming = true),
                SearchField("author", "Автор", 1.0f, listOf(author), list = true, naming = true),
                SearchField("annotation", "Аннотация", 0.6f, listOf(text)),
            ),
            language,
        )

    private val documents =
        listOf(
            doc(1, "Stolen Memories", "Herandu Games", "A detective story in a rainy city."),
            doc(2, "Beach Day", "Somebody", "Her clothes were stolen at the beach, and the day went on from there."),
            doc(3, "Повелитель драконов", "Иван Петров", "Юноша находит яйцо дракона и становится всадником.", "ru"),
        )

    private val context =
        object : SearchContext {
            override fun nearest(line: String): Map<ItemKey, SearchNearest> = emptyMap()

            override fun documents(keys: Collection<ItemKey>) =
                documents.filter { it.key in keys }.associateBy { it.key }

            override fun texts(key: ItemKey, fields: Collection<String>): Map<String, String> = emptyMap()
        }

    @Test
    fun `the two documents match as one item and only the changed section is replaced`() {
        val key = documents.first().key
        fun chapters(text: String?) =
            SearchDocument(
                key,
                listOfNotNull(
                    text?.let { SearchField("part:1", "1", 0.5f, listOf(it), group = "parts", counted = true) }
                ),
                "en",
                SearchSection.CHAPTERS,
            )
        LuceneSearch(Files.createTempDirectory("sections")).use { search ->
            fun found(line: String) = search.search("books", line, "en", context).keys
            fun write(doc: SearchDocument) = search.update("books", listOf(doc), emptyList(), Threads)
            search.rebuild("books", sequenceOf(documents.first()))
            write(chapters("Memories of the lighthouse"))
            assertEquals("en", search.chapterLanguage("books", key))
            assertEquals(listOf(key), found("detective lighthouse"))
            assertTrue(found("memories absent").isEmpty())
            write(doc(1, "Harbour", "Somebody", "A beach"))
            assertEquals(listOf(key), found("harbour lighthouse"))
            assertTrue(found("detective").isEmpty())
            write(chapters(null))
            assertTrue(found("lighthouse").isEmpty())
            assertEquals(listOf(key), found("harbour"))
            val name = SearchField("annotation", "Text", 0.6f, listOf("Alice"), counted = true)
            write(SearchDocument(key, listOf(name), "en"))
            write(chapters("Alice finds emeralds"))
            val counts = search.mentions("books", listOf(key), mapOf("a" to listOf("Alice")))
            assertEquals(2, counts[key]?.get("a"))
            search.remove("books", listOf(key))
            assertTrue(found("emeralds").isEmpty())
            assertTrue(found("alice").isEmpty())
        }
    }

    @Test
    fun `words in any form, names typed in part, Russian endings`() {
        LuceneSearch(Files.createTempDirectory("search")).use { search ->
            search.rebuild("books", documents.asSequence())
            // The words standing together in one text beat a title that has one of them
            val clothes = search.search("books", "stolen clothes", "en", context)
            assertEquals(2L, clothes.keys.first().id)
            // A developer's name typed in part
            assertEquals(listOf(1L), search.search("books", "herand", "en", context).keys.map { it.id })
            // Another case of a Russian word
            assertEquals(listOf(3L), search.search("books", "драконы", "ru", context).keys.map { it.id })

            val match = search.matches("books", clothes, clothes.keys, context).getValue(ItemKey("test", 2))
            // The field by its key: the application tells where in the work it is
            assertEquals("annotation", match.field)
            assertTrue(match.highlights.isNotEmpty())
        }
    }

    @Test
    fun `found by the meaning of a passage of a chapter, the passage shown whole`() {
        val chapter = "Дождь шёл всю ночь. Наутро они встретились у маяка. И долго молчали, глядя на море."
        val scene = chapter.indexOf("Наутро")
        val withChapter =
            SearchDocument(
                ItemKey("test", 4),
                listOf(
                    SearchField("title", "Название", 1.0f, listOf("Тихий берег"), naming = true),
                    SearchField("annotation", "Аннотация", 0.6f, listOf("История о двух людях у моря.")),
                    SearchField("part:1", "Глава 1", 0.5f, listOf(chapter)),
                ),
                "ru",
            )
        val other =
            SearchDocument(
                ItemKey("test", 5),
                listOf(SearchField("title", "Название", 1.0f, listOf("Другое"), naming = true)),
                "ru",
            )
        val byMeaning =
            object : SearchContext by context {
                // The application's: the scene of the chapter nearest
                override fun nearest(line: String) =
                    mapOf(ItemKey("test", 4) to SearchNearest(0.9, SearchPassage("part:1", scene, chapter.length)))

                override fun documents(keys: Collection<ItemKey>) =
                    listOf(withChapter, other).filter { it.key in keys }.associateBy { it.key }
            }
        LuceneSearch(Files.createTempDirectory("search")).use { search ->
            search.rebuild("books", sequenceOf(withChapter, other))
            val found = search.search("books", "свидание у маяка утром", "ru", byMeaning)
            assertEquals(4L, found.keys.first().id)
            val nearest = found.nearest.getValue(ItemKey("test", 4))
            assertEquals("part:1", nearest.field)
            assertEquals(chapter.substring(scene), nearest.text(withChapter))
            val shown =
                search.matches("books", found, listOf(ItemKey("test", 4)), byMeaning).getValue(ItemKey("test", 4))
            assertEquals("part:1", shown.field)
            // The passage whole, every sentence of it: its vector found the work, not one sentence's
            assertTrue(shown.byMeaning, shown.text)
            assertEquals(chapter.substring(scene).trim(), shown.text)
        }
    }

    @Test
    fun `a work found by a passage of no long phrase is shown with the passage`() {
        val tags = "exhibitionism, nudity, public"
        val doc =
            SearchDocument(
                ItemKey("test", 8),
                listOf(
                    SearchField("title", "Название", 1.0f, listOf("Обнажённая"), naming = true),
                    SearchField("tags", "Теги", 0.9f, listOf(tags)),
                ),
                "ru",
            )
        val byMeaning =
            object : SearchContext by context {
                override fun nearest(line: String) =
                    mapOf(ItemKey("test", 8) to SearchNearest(0.9, SearchPassage("tags", 0, tags.length)))

                override fun documents(keys: Collection<ItemKey>) =
                    listOf(doc).filter { it.key in keys }.associateBy { it.key }
            }
        LuceneSearch(Files.createTempDirectory("search")).use { search ->
            search.rebuild("books", sequenceOf(doc))
            val found = search.search("books", "голышом", "ru", byMeaning)
            val shown = search.matches("books", found, found.keys, byMeaning).getValue(ItemKey("test", 8))
            assertEquals("tags", shown.field)
            assertEquals(tags, shown.text)
        }
    }

    @Test
    fun `a work of a thousand chapters is one field of chapters searched`() {
        val chapters =
            (1..1100).map {
                SearchField(
                    "part:$it",
                    "Глава $it",
                    0.5f,
                    listOf("Глава о том, как прошёл день номер $it."),
                    group = "parts",
                )
            }
        val long =
            SearchDocument(
                ItemKey("test", 7),
                listOf(SearchField("title", "Название", 1.0f, listOf("Долгая сага"), naming = true)) + chapters,
                "ru",
            )
        LuceneSearch(Files.createTempDirectory("search")).use { search ->
            search.rebuild("books", sequenceOf(long))
            val found = search.search("books", "прошёл день", "ru", context)
            assertEquals(listOf(7L), found.keys.map { it.id })
        }
    }

    @Test
    fun `the index is kept between the runs, the documents written again opened as they were left`() {
        val dir = Files.createTempDirectory("search")
        LuceneIndex(dir.resolve("types").resolve("books").resolve("search-index")).use { index ->
            index.update(documents, emptyList(), Threads)
            index.search { searcher -> assertEquals(3, index.items(searcher)) }
        }
        // Another run: the index opened again as it was left, a changed work written again, the others taken out
        LuceneIndex(dir.resolve("types").resolve("books").resolve("search-index")).use { index ->
            val changed = listOf(documents[0], doc(2, "Beach Night", "Somebody", "The night at the beach."))
            index.update(changed, documents.map { it.key } - changed.map { it.key }.toSet(), Threads)
            index.search { searcher -> assertEquals(2, index.items(searcher)) }
        }
        LuceneSearch(dir).use { search ->
            assertEquals(listOf(2L), search.search("books", "night", "en", context).keys.map { it.id })
            assertTrue(search.search("books", "драконы", "ru", context).keys.isEmpty())
        }
    }

    @Test
    fun `an update is found without a rebuild, and tells when the document was written`() {
        LuceneSearch(Files.createTempDirectory("search")).use { search ->
            search.rebuild("books", documents.take(1).asSequence())
            val added = doc(9, "Lighthouse Keeper", "Nobody", "A quiet game about a lighthouse.")
            val before = System.currentTimeMillis()
            search.update("books", listOf(added), emptyList(), Threads)
            val found = search.search("books", "lighthouse", "en", context)
            assertEquals(listOf(9L), found.keys.map { it.id })
            assertTrue(found.written.getValue(added.key) >= before)
            search.update("books", emptyList(), listOf(ItemKey("test", 9)), Threads)
            assertTrue(search.search("books", "lighthouse", "en", context).keys.isEmpty())
        }
    }

    @Test
    fun `a chapter a card names alone is read only where the index holds the line's words`() {
        val key = ItemKey("test", 6)
        val chapters =
            mapOf(
                "part:1" to "Дождь шёл всю ночь, и никто не выходил из дома до самого утра.",
                "part:2" to "Корабль шёл к берегу. Старый смотритель маяка зажёг огонь над тёмной бухтой.",
            )
        val title = SearchField("title", "Название", 1.0f, listOf("Северный берег"), naming = true)
        fun chapter(field: String, values: List<String>) =
            SearchField(field, field, 0.5f, values, group = "parts", counted = true, read = values.isNotEmpty())
        val whole = SearchDocument(key, listOf(title) + chapters.map { (f, t) -> chapter(f, listOf(t)) }, "ru")
        // As a card has it: the chapters named alone
        val card = SearchDocument(key, listOf(title) + chapters.keys.map { chapter(it, emptyList()) }, "ru")
        val asked = ArrayList<String>()
        val ofCard =
            object : SearchContext by context {
                override fun documents(keys: Collection<ItemKey>) = mapOf(key to card).filterKeys { it in keys }

                override fun texts(key: ItemKey, fields: Collection<String>): Map<String, String> {
                    asked += fields
                    return chapters.filterKeys { it in fields }
                }
            }
        LuceneSearch(Files.createTempDirectory("search")).use { search ->
            search.rebuild("books", sequenceOf(whole))
            val inTitle = search.search("books", "северный берег", "ru", ofCard)
            assertEquals("title", search.matches("books", inTitle, inTitle.keys, ofCard).getValue(key).field)
            assertTrue(asked.isEmpty(), "no chapter read of a work whose words are in its title: $asked")

            val inChapter = search.search("books", "смотритель маяка", "ru", ofCard)
            val shown = search.matches("books", inChapter, inChapter.keys, ofCard).getValue(key)
            assertEquals("part:2", shown.field)
            assertTrue("маяка" in shown.text, shown.text)
            assertTrue(asked.isNotEmpty(), "the chapters read where the index holds the words")
        }
    }
}
