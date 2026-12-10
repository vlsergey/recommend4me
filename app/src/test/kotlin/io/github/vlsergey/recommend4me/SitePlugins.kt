package io.github.vlsergey.recommend4me

import io.github.vlsergey.recommend4me.contenttype.Books
import io.github.vlsergey.recommend4me.contenttype.ContentType
import io.github.vlsergey.recommend4me.contenttype.StandardNumbers
import io.github.vlsergey.recommend4me.encoder.EncodedPieces
import io.github.vlsergey.recommend4me.encoder.ImageEncoder
import io.github.vlsergey.recommend4me.encoder.PieceEncoder
import io.github.vlsergey.recommend4me.encoder.PieceProjection
import io.github.vlsergey.recommend4me.encoder.TextEncoder
import io.github.vlsergey.recommend4me.encoder.TextKind
import io.github.vlsergey.recommend4me.scenario.agent.AgentNoteSteps
import io.github.vlsergey.recommend4me.scenario.author.AuthorSteps
import io.github.vlsergey.recommend4me.scenario.draft.DraftSteps
import io.github.vlsergey.recommend4me.scenario.item.ListSteps
import io.github.vlsergey.recommend4me.scenario.manner.MannerSteps
import io.github.vlsergey.recommend4me.scenario.model.FieldComparisonSteps
import io.github.vlsergey.recommend4me.scenario.model.PredictionSteps
import io.github.vlsergey.recommend4me.scenario.search.PieceSteps
import io.github.vlsergey.recommend4me.scenario.search.SearchSteps
import io.github.vlsergey.recommend4me.scenario.site.SiteSource
import io.github.vlsergey.recommend4me.scenario.size.SizeSteps
import io.github.vlsergey.recommend4me.scenario.size.WordsPerCharSteps
import io.github.vlsergey.recommend4me.scenario.suggestion.LayerSteps
import io.github.vlsergey.recommend4me.scenario.suggestion.SuggesterSteps
import io.github.vlsergey.recommend4me.scenario.suggestion.TagOfferSteps
import io.github.vlsergey.recommend4me.scenario.suggestion.ValueModelSteps
import io.github.vlsergey.recommend4me.scenario.tag.TagDescriptionSteps
import io.github.vlsergey.recommend4me.scenario.tag.TagKeySteps
import io.github.vlsergey.recommend4me.scenario.tag.TagSortSteps
import io.github.vlsergey.recommend4me.scenario.universe.OriginalSteps
import io.github.vlsergey.recommend4me.source.Source
import io.github.vlsergey.recommend4me.tag.TagCatalogue
import io.github.vlsergey.recommend4me.tag.TagEntry
import io.github.vlsergey.recommend4me.universe.UniverseCatalogue
import io.github.vlsergey.recommend4me.universe.UniverseCharacter
import io.github.vlsergey.recommend4me.universe.UniverseClass
import io.github.vlsergey.recommend4me.universe.UniverseEntry
import kotlin.math.sqrt
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean

/**
 * The plugins of the site of the tests (`site`, [SiteSource]): the site's source, a catalogue of universes and tags,
 * and an encoder of texts by their words.
 */
@TestConfiguration
class SitePlugins {
    @Bean fun siteSource(): Source = SiteSource()

    /**
     * The sites of the scenarios whose models are of their own works alone: `site-pages-and-tags.feature`,
     * `site-universes.feature` and `universe-characters.feature`, `originals.feature`, `universe-drafts.feature`; and
     * of the descriptions of the tags ([TagDescriptionSteps]), whose requests of the site are its own alone.
     */
    @Bean fun tagSite(): Source = SiteSource(TagOfferSteps.SITE, TagOfferSteps.TYPE)

    /** The content type of the site of the tags ([TagOfferSteps.TYPE]), a kind of books of its own. */
    @Bean
    fun tagType(): ContentType =
        ContentType(
            TagOfferSteps.TYPE,
            universes = true,
            facets = Books.TYPE.facets,
            layer = Books.TYPE.layer,
            numbers = Books.TYPE.numbers,
        )

    @Bean fun universeSite(): Source = SiteSource("universesite")

    /** The site of the scenarios of the tags' keys (`tag-keys.feature`): its tags' model learnt of its works alone. */
    @Bean fun tagKeySite(): Source = SiteSource(TagKeySteps.SITE)

    /** The site of the scenarios of the tags of universes (`tag-universes.feature`), of the agents' books. */
    @Bean fun tagUniverseSite(): Source = SiteSource(TagSortSteps.SITE, AgentNoteSteps.TYPE)

    /** The site of the scenarios of the AI agents' notes (`agent-notes.feature`), of the agents' books. */
    @Bean fun noteSite(): Source = SiteSource(AgentNoteSteps.SITE, AgentNoteSteps.TYPE)

    /**
     * The content type of the scenarios of the agents and of the tags of universes ([AgentNoteSteps.TYPE]), a kind of
     * books of its own: their works and answers move no model nor pair of works of the other scenarios' books.
     */
    @Bean
    fun agentType(): ContentType =
        ContentType(
            AgentNoteSteps.TYPE,
            universes = true,
            facets = Books.TYPE.facets,
            layer = Books.TYPE.layer,
            numbers = Books.TYPE.numbers,
        )

    @Bean fun originalSite(): Source = SiteSource(OriginalSteps.SITE)

    @Bean fun draftSite(): Source = SiteSource(DraftSteps.SITE)

    @Bean fun descriptionSite(): Source = SiteSource(TagDescriptionSteps.SITE)

    /** The site of the comparison of a field's methods: the works it is compared on are its own alone. */
    @Bean fun comparisonSite(): Source = SiteSource(FieldComparisonSteps.SITE)

    /**
     * The site of the scenario of every suggester (SuggesterSteps): the works a facet is fitted on are its own alone.
     */
    @Bean fun suggestersSite(): Source = SiteSource(SuggesterSteps.SITE)

    /**
     * The site of the scenarios of every value learnt of its own answers (ValueModelSteps): its characters and
     * universes are learnt of its own works alone.
     */
    @Bean fun valueModelsSite(): Source = SiteSource(ValueModelSteps.SITE, castLine = true)

    /**
     * The site of the scenarios of the fields the model works out of a work its site is silent of (LayerSteps): the
     * works the kind and the age rating are learnt of are its own alone.
     */
    @Bean fun layerSite(): Source = SiteSource(LayerSteps.SITE)

    /** The site of the scenario of the expectations of the works (PredictionSteps), whose predictions it forgets. */
    @Bean fun predictSite(): Source = SiteSource(PredictionSteps.SITE)

    /**
     * The content type of the scenario whose computations are over every work of a type — the projection of the pieces
     * learnt, every stage set at nought by it (`search-pieces.feature`) —, a kind of books of its own, and its site:
     * what it does to its type no other class's works see.
     */
    @Bean
    fun piecesType(): ContentType =
        ContentType(
            PieceSteps.TYPE,
            universes = true,
            facets = Books.TYPE.facets,
            layer = Books.TYPE.layer,
            numbers = Books.TYPE.numbers,
        )

    @Bean fun piecesSite(): Source = SiteSource(PieceSteps.SITE, PieceSteps.TYPE)

    /**
     * The content type of the scenario of a work of more windows than the reranker reads (`search.feature`), a kind of
     * books of its own, and its site: the centre of its windows learnt anew of that many no other scenario's search
     * sees.
     */
    @Bean
    fun chapteredType(): ContentType =
        ContentType(
            SearchSteps.TYPE,
            universes = true,
            facets = Books.TYPE.facets,
            layer = Books.TYPE.layer,
            numbers = Books.TYPE.numbers,
        )

    @Bean fun chapteredSite(): Source = SiteSource(SearchSteps.SITE, SearchSteps.TYPE)

    /**
     * The content type of the scenario of the words to a character of one example (`sizes.feature`) and its two sites:
     * the words to a character its model learns are of their works alone, of no other scenario's chapters.
     */
    @Bean
    fun sizesType(): ContentType =
        ContentType(
            WordsPerCharSteps.TYPE,
            universes = true,
            facets = Books.TYPE.facets,
            layer = Books.TYPE.layer,
            numbers = Books.TYPE.numbers,
        )

    @Bean
    fun sizesSiteA(): Source =
        SiteSource(WordsPerCharSteps.SITE_A, WordsPerCharSteps.TYPE, listOf(StandardNumbers.WORDS.asNumber()))

    @Bean
    fun sizesSiteB(): Source =
        SiteSource(WordsPerCharSteps.SITE_B, WordsPerCharSteps.TYPE, listOf(StandardNumbers.CHARS.asNumber()))

    /**
     * The content type of the scenario of the words to a character (`sizes.feature`) and its two sites, which name the
     * works' authors — one states the words, the other the characters: the model learns of their works alone.
     */
    @Bean
    fun sizedType(): ContentType =
        ContentType(
            SizeSteps.TYPE,
            universes = true,
            facets = Books.TYPE.facets,
            layer = Books.TYPE.layer,
            numbers = Books.TYPE.numbers,
        )

    @Bean
    fun sizedSiteA(): Source =
        SiteSource(SizeSteps.SITE_A, SizeSteps.TYPE, listOf(StandardNumbers.WORDS.asNumber()), authored = true)

    @Bean
    fun sizedSiteB(): Source =
        SiteSource(SizeSteps.SITE_B, SizeSteps.TYPE, listOf(StandardNumbers.CHARS.asNumber()), authored = true)

    /**
     * The content type of the scenarios of the authors' pairs (`author-pairs.feature`) and its two sites, which name
     * the works' authors: the model of the authors' pairs learns of the type's merges and pairs told apart alone, of no
     * other class's.
     */
    @Bean
    fun pennedType(): ContentType =
        ContentType(
            AuthorSteps.TYPE,
            universes = true,
            facets = Books.TYPE.facets,
            layer = Books.TYPE.layer,
            numbers = Books.TYPE.numbers,
        )

    @Bean fun pennedSiteA(): Source = SiteSource(AuthorSteps.SITE_A, AuthorSteps.TYPE, authored = true)

    @Bean fun pennedSiteB(): Source = SiteSource(AuthorSteps.SITE_B, AuthorSteps.TYPE, authored = true)

    /**
     * The content type of the scenarios of the manners of the texts (`manners.feature`) and its site, which names the
     * works' authors: the tops of its languages of its works alone, of no other class's.
     */
    @Bean
    fun wordedType(): ContentType =
        ContentType(
            MannerSteps.TYPE,
            universes = true,
            facets = Books.TYPE.facets,
            layer = Books.TYPE.layer,
            numbers = Books.TYPE.numbers,
        )

    @Bean fun wordedSite(): Source = SiteSource(MannerSteps.SITE, MannerSteps.TYPE, authored = true)

    /**
     * The content type of the scenario of a site of more works than a portion (`volume.feature`) and its site: its ten
     * thousand works in no other scenario's list or search of the duplicates.
     */
    @Bean
    fun massedType(): ContentType =
        ContentType(
            ListSteps.TYPE,
            universes = true,
            facets = Books.TYPE.facets,
            layer = Books.TYPE.layer,
            numbers = Books.TYPE.numbers,
        )

    @Bean fun massedSite(): Source = SiteSource(ListSteps.SITE, ListSteps.TYPE, described = true)

    @Bean fun wordsEncoder(): WordsEncoder = WordsEncoder()

    @Bean fun pixelsEncoder(): ImageEncoder = PixelsEncoder()

    @Bean fun fakeCatalogue(): FakeCatalogue = FakeCatalogue()

    /**
     * A catalogue of two universes of space opera, each with the same two characters and a station, a place; its texts
     * in English; the first stating its tag on the test sites ([SPACE_SAGA]). And of the concepts tags are bound to: a
     * hull, named in Russian too, and the kinds of ship it and others are.
     */
    class FakeCatalogue : UniverseCatalogue, TagCatalogue {
        override val id = "fake"

        private fun en(text: String) = mapOf("en" to text)

        private val hull =
            TagEntry(
                "E1",
                mapOf("en" to "Hull", "ru" to "Корпус"),
                mapOf("en" to listOf("Ship hull")),
                mapOf("en" to "the body of a ship"),
                "https://fake.example/E1",
            )
        private val vessel =
            TagEntry(
                "E2",
                mapOf("en" to "Vessel", "ru" to "Судно"),
                emptyMap(),
                mapOf("en" to "a ship"),
                "https://fake.example/E2",
            )

        override fun find(text: String, languages: List<String>) =
            when {
                "hull" in text.lowercase() || text == "E1" -> listOf(hull)
                "vessel" in text.lowercase() || text == "E2" -> listOf(vessel)
                else -> emptyList()
            }

        private val craft =
            TagEntry("E3", mapOf("en" to "Craft", "ru" to "Аппарат"), emptyMap(), emptyMap(), "https://fake.example/E3")

        private val sail =
            TagEntry("E4", mapOf("en" to "Sail", "ru" to "Парус"), emptyMap(), emptyMap(), "https://fake.example/E4")

        private val keel =
            TagEntry("E6", mapOf("en" to "Keel", "ru" to "Киль"), emptyMap(), emptyMap(), "https://fake.example/E6")

        private val dinghy =
            TagEntry("E7", mapOf("en" to "Dinghy", "ru" to "Шлюпка"), emptyMap(), emptyMap(), "https://fake.example/E7")

        override fun entries(ids: Collection<String>, languages: List<String>) =
            listOf(hull, vessel, craft, sail, keel, dinghy).filter { it.id in ids }

        /**
         * Whether it answers nothing of what its entries are a kind of, as a catalogue whose service is down: what a
         * test says, and takes back.
         */
        @Volatile var silent = false

        /** The characters it lists no more, as a test says, and takes back. */
        @Volatile var unlisted: Set<String> = emptySet()

        /**
         * A hull is a kind of vessel, a vessel a kind of craft; a sail a kind of craft too; a keel and a dinghy kinds
         * of vessel. Nothing while [silent].
         */
        override fun above(ids: Collection<String>): Map<String, List<String>> {
            check(!silent) { "The catalogue is silent" }
            return mapOf(
                    "E1" to listOf("E2"),
                    "E2" to listOf("E3"),
                    "E4" to listOf("E3"),
                    "E6" to listOf("E2"),
                    "E7" to listOf("E2"),
                )
                .filterKeys { it in ids }
        }

        /** The universes; of the first, its tag on the test sites when the statement of it (P1) is asked. */
        private fun entries(languages: List<String>, properties: Set<String> = emptySet()) =
            listOf(
                UniverseEntry(
                    "U1",
                    en("Space opera"),
                    en("Ships and pilots"),
                    "https://fake.example/U1",
                    languages,
                    if ("P1" in properties) mapOf("P1" to listOf(SPACE_SAGA)) else emptyMap(),
                ),
                UniverseEntry("U2", en("Fleet"), en("More ships"), "https://fake.example/U2", languages),
                UniverseEntry("U3", en("Deep sea"), en("Submarines"), "https://fake.example/U3", languages),
                UniverseEntry("U4", en("Saga of figures"), en("Many people"), "https://fake.example/U4", languages),
                UniverseEntry("U5", en("Hidden village"), en("Ninjas"), "https://fake.example/U5", languages),
                UniverseEntry("U6", en("Night city"), en("Masked heroes"), "https://fake.example/U6", languages),
                UniverseEntry("U7", en("Twin harbour"), en("Sailors"), "https://fake.example/U7", languages),
            )

        override fun findUniverses(name: String, languages: List<String>) =
            if ("space" in name.lowercase()) entries(languages).take(1) else emptyList()

        override fun universe(id: String, languages: List<String>, properties: Set<String>) =
            entries(languages, properties).firstOrNull { it.id == id }

        override fun characters(id: String, languages: List<String>, properties: Set<String>) =
            when (id) {
                FIGURES -> figures(languages)
                NINJAS -> ninjas(languages)
                MASKS -> masks(languages)
                HARBOUR -> sailors(languages)
                else -> spaceCharacters(id, languages, properties)
            }.filter { it.id !in unlisted }

        /**
         * The ninjas of the hidden village (U5), named in Russian as Wikidata names the Japanese, by Polivanov's
         * system: the scenarios of a character found by a site's spelling of the name.
         */
        private fun ninjas(languages: List<String>) =
            listOf("N1" to "Наруто Удзумаки", "N2" to "Оротимару", "N3" to "Сакура Харуно").map { (id, name) ->
                UniverseCharacter(
                    id,
                    mapOf("ru" to name),
                    emptyMap(),
                    emptyMap(),
                    "https://fake.example/$id",
                    languages,
                    listOf("K1"),
                )
            }

        /**
         * The night city's hero and the person behind the mask (U6), each said the same as the other and neither the
         * real name more than the other: one character, of the two the user chooses; and a woman of the city besides.
         */
        private fun masks(languages: List<String>) =
            listOf("M1" to "Night Owl", "M2" to "Owen Hart", "M3" to "Nora Vale").map { (id, name) ->
                val page = "https://fake.example/$id"
                UniverseCharacter(
                    id,
                    en(name),
                    emptyMap(),
                    emptyMap(),
                    page,
                    languages,
                    listOf("K1"),
                    sameAs = MASKED[id].orEmpty(),
                )
            }

        /**
         * The sailors of the twin harbour (U7), each an entry of its own, none said the same as another: the scenarios
         * of the characters the user makes one and parts again.
         */
        private fun sailors(languages: List<String>) =
            listOf("H1" to "Ada Reed", "H2" to "Ada Rid", "H3" to "Bo Lane", "H4" to "Cy Moor").map { (id, name) ->
                UniverseCharacter(
                    id,
                    en(name),
                    emptyMap(),
                    emptyMap(),
                    "https://fake.example/$id",
                    languages,
                    listOf("K1"),
                )
            }

        /**
         * The people of the saga of figures (U4), of the scenarios of every value learnt of its own answers: two named,
         * ten more numbered.
         */
        private fun figures(languages: List<String>) =
            (listOf("Aria Vell", "Bram Holt") + (1..FIGURES_NUMBERED).map { "Figure $it" }).mapIndexed { k, name ->
                val page = "https://fake.example/F$k"
                UniverseCharacter("F$k", en(name), emptyMap(), emptyMap(), page, languages, listOf("K1"))
            }

        /** The characters of the universes of space opera, the deep sea one of its own besides. */
        private fun spaceCharacters(id: String, languages: List<String>, properties: Set<String>) =
            listOf(
                UniverseCharacter(
                    "C1",
                    en("Pilot"),
                    mapOf("en" to listOf("The Pilot")),
                    emptyMap(),
                    "https://fake.example/C1",
                    languages,
                    listOf("K1"),
                    properties = if ("P1" in properties) mapOf("P1" to listOf("Space Pilot")) else emptyMap(),
                ),
                UniverseCharacter(
                    "C2",
                    en("Captain"),
                    emptyMap(),
                    en("Of the fleet"),
                    "https://fake.example/C2",
                    languages,
                    listOf("K1"),
                    properties = if ("P1" in properties) mapOf("P1" to listOf("Space Captain")) else emptyMap(),
                ),
                UniverseCharacter(
                    "S1",
                    en("Station"),
                    emptyMap(),
                    en("Where ships dock"),
                    "https://fake.example/S1",
                    languages,
                    listOf("K2"),
                ),
            ) +
                // The deep sea has a character of its own, no model of the tests has learnt of
                if (id == "U3")
                    listOf(
                        UniverseCharacter(
                            "C3",
                            en("Diver"),
                            emptyMap(),
                            en("Of the deep"),
                            "https://fake.example/C3",
                            languages,
                            listOf("K1"),
                        )
                    )
                else emptyList()

        override fun classes(ids: Collection<String>, languages: List<String>) =
            listOf(
                    UniverseClass("K1", en("person"), true, languages),
                    UniverseClass("K2", en("place"), false, languages),
                )
                .filter { it.id in ids }

        companion object {
            /** The tag of the universe U1 on the test sites, as the catalogue states it (P1). */
            const val SPACE_SAGA = "Space Opera Saga"

            /** The universe of many people: the saga of figures. */
            const val FIGURES = "U4"

            /** The universe of the ninjas, named as Wikidata names the Japanese. */
            const val NINJAS = "U5"

            /** The universe of a hero and the person behind the mask, one character of two entries. */
            const val MASKS = "U6"

            /** The universe of the sailors the user makes one and parts again. */
            const val HARBOUR = "U7"

            /** Of the night city, the hero and the person behind the mask each said the same as the other. */
            val MASKED = mapOf("M1" to listOf("M2"), "M2" to listOf("M1"))

            /** The people of the saga of figures numbered, besides the two named. */
            private const val FIGURES_NUMBERED = 10
        }
    }

    /** Texts as bags of their words, hashed into a few dimensions: alike words, alike vectors. */
    class WordsEncoder : TextEncoder {
        override val id = "words"
        override val dim = 512

        /**
         * Whether its model is in the folder of the models, as a real encoder's is once the user put it there — not on
         * the first start before: what a test says, and takes back.
         */
        @Volatile var inFolder = true

        override fun ready() = inFolder

        /**
         * What a scenario does as the windows of the chapters are encoded — the user pressing on a page while the work
         * encoding them runs —; nothing of none.
         */
        @Volatile var encodingWindows: ((List<String>) -> Unit)? = null

        override fun encode(texts: List<String>, kind: TextKind): List<FloatArray?> = texts.map { text ->
            val v = FloatArray(dim)
            Regex("\\p{L}+").findAll(text.lowercase()).forEach { w ->
                v[Math.floorMod(w.value.take(5).hashCode(), dim)] += 1f
            }
            val n = sqrt(v.sumOf { it.toDouble() * it }).toFloat()
            if (n == 0f) null else FloatArray(dim) { v[it] / n }
        }

        override fun encodeWindows(texts: List<String>): List<List<FloatArray>> {
            encodingWindows?.invoke(texts)
            return encode(texts).map { listOfNotNull(it) }
        }

        override fun windowSpans(text: String): List<IntRange> =
            if (text.isBlank()) emptyList() else listOf(text.indices)

        override val pieces: PieceEncoder = WordPieces(this)
    }

    /**
     * The pieces of the tests: every word of a text a piece, its vector one of numbers drawn at random by the word — of
     * a word the same wherever it stands, of two words far apart — projected as asked, of unit length.
     */
    class WordPieces(private val words: WordsEncoder) : PieceEncoder {
        override val id = "words/pieces"
        override val width = 64

        override fun ready() = true

        private val word = Regex("\\p{L}+")

        private fun vectorOf(w: String, projection: PieceProjection?): FloatArray {
            val draw = java.util.Random(w.lowercase().hashCode().toLong())
            val v = FloatArray(width) { draw.nextGaussian().toFloat() }
            val p =
                projection?.rows?.let { rows ->
                    FloatArray(rows.size) { k -> rows[k].indices.sumOf { rows[k][it].toDouble() * v[it] }.toFloat() }
                } ?: v
            val n = sqrt(p.sumOf { it.toDouble() * it }).toFloat()
            return if (n > 0) FloatArray(p.size) { p[it] / n } else p
        }

        override fun encode(texts: List<String>, projection: PieceProjection?): List<EncodedPieces> = texts.map { t ->
            EncodedPieces(
                words.encodeWindows(listOf(t)).first(),
                word.findAll(t).map { vectorOf(it.value, projection) }.toList(),
                words.windowSpans(t),
            )
        }

        override fun encodeWhole(texts: List<String>, projection: PieceProjection?): List<EncodedPieces> =
            texts.map { t ->
                if (t.isBlank()) EncodedPieces(emptyList(), emptyList(), emptyList())
                else
                    EncodedPieces(
                        listOfNotNull(words.encode(listOf(t)).single()),
                        word.findAll(t).map { vectorOf(it.value, projection) }.toList(),
                        listOf(t.indices),
                    )
            }

        override fun query(line: String, projection: PieceProjection?): List<FloatArray> =
            word.findAll(line).map { vectorOf(it.value, projection) }.toList()

        override fun pieceSpans(text: String): List<IntRange?> = word.findAll(text).map { it.range }.toList()
    }
}
