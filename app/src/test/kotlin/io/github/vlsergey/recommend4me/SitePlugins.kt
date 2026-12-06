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
import io.github.vlsergey.recommend4me.scenario.author.AuthorSteps
import io.github.vlsergey.recommend4me.scenario.draft.DraftSteps
import io.github.vlsergey.recommend4me.scenario.item.ListSteps
import io.github.vlsergey.recommend4me.scenario.manner.MannerSteps
import io.github.vlsergey.recommend4me.scenario.model.FieldComparisonSteps
import io.github.vlsergey.recommend4me.scenario.model.PredictionSteps
import io.github.vlsergey.recommend4me.scenario.part.PartVectorSteps
import io.github.vlsergey.recommend4me.scenario.search.PieceSteps
import io.github.vlsergey.recommend4me.scenario.search.SearchSteps
import io.github.vlsergey.recommend4me.scenario.site.SitePage
import io.github.vlsergey.recommend4me.scenario.size.SizeSteps
import io.github.vlsergey.recommend4me.scenario.size.WordsPerCharSteps
import io.github.vlsergey.recommend4me.scenario.suggestion.LayerSteps
import io.github.vlsergey.recommend4me.scenario.suggestion.PortionSteps
import io.github.vlsergey.recommend4me.scenario.suggestion.SuggesterSteps
import io.github.vlsergey.recommend4me.scenario.suggestion.ValueModelSteps
import io.github.vlsergey.recommend4me.scenario.tag.TagDescriptionSteps
import io.github.vlsergey.recommend4me.scenario.universe.OriginalSteps
import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.CardDecor
import io.github.vlsergey.recommend4me.source.CatalogueJobs
import io.github.vlsergey.recommend4me.source.FacetDecor
import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.FacetRole
import io.github.vlsergey.recommend4me.source.FacetValue
import io.github.vlsergey.recommend4me.source.ItemHead
import io.github.vlsergey.recommend4me.source.ItemStore
import io.github.vlsergey.recommend4me.source.NumberDef
import io.github.vlsergey.recommend4me.source.PageDecor
import io.github.vlsergey.recommend4me.source.PageDownload
import io.github.vlsergey.recommend4me.source.SeriesData
import io.github.vlsergey.recommend4me.source.SeriesWork
import io.github.vlsergey.recommend4me.source.Source
import io.github.vlsergey.recommend4me.source.SourceContext
import io.github.vlsergey.recommend4me.source.SourceSchema
import io.github.vlsergey.recommend4me.source.TextDef
import io.github.vlsergey.recommend4me.source.WantedPage
import io.github.vlsergey.recommend4me.tag.TagCatalogue
import io.github.vlsergey.recommend4me.tag.TagEntry
import io.github.vlsergey.recommend4me.universe.CatalogueLookup
import io.github.vlsergey.recommend4me.universe.LayerDraft
import io.github.vlsergey.recommend4me.universe.UniverseCatalogue
import io.github.vlsergey.recommend4me.universe.UniverseCharacter
import io.github.vlsergey.recommend4me.universe.UniverseClass
import io.github.vlsergey.recommend4me.universe.UniverseEntry
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import java.time.Instant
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
    @Bean fun tagSite(): Source = SiteSource("tagsite")

    @Bean fun universeSite(): Source = SiteSource("universesite")

    @Bean fun originalSite(): Source = SiteSource(OriginalSteps.SITE)

    @Bean fun draftSite(): Source = SiteSource(DraftSteps.SITE)

    @Bean fun portionSite(): Source = SiteSource(PortionSteps.SITE)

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
     * The content type of the scenario of the vectors of the chapters (`part-vectors.feature`), whose stage of the
     * chapters' windows it sets at nought and turns by hand, a kind of books of its own, and its site: the stages of
     * every other class's works, which wait for that one, go on as the background turns them.
     */
    @Bean
    fun partsType(): ContentType =
        ContentType(
            PartVectorSteps.TYPE,
            universes = true,
            facets = Books.TYPE.facets,
            layer = Books.TYPE.layer,
            numbers = Books.TYPE.numbers,
        )

    @Bean fun partsSite(): Source = SiteSource(PartVectorSteps.SITE, PartVectorSteps.TYPE)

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

    @Bean fun massedSite(): Source = SiteSource(ListSteps.SITE, ListSteps.TYPE)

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
            )

        override fun findUniverses(name: String, languages: List<String>) =
            if ("space" in name.lowercase()) entries(languages).take(1) else emptyList()

        override fun universe(id: String, languages: List<String>, properties: Set<String>) =
            entries(languages, properties).firstOrNull { it.id == id }

        override fun characters(id: String, languages: List<String>, properties: Set<String>) =
            if (id == FIGURES) figures(languages) else spaceCharacters(id, languages, properties)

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

            /** The people of the saga of figures numbered, besides the two named. */
            private const val FIGURES_NUMBERED = 10
        }
    }

    /**
     * A site whose pages of a work ([SitePage]) state its title, its tags to suggest, its annotation, its pairings the
     * application works out from the line the site writes them in, its series, its fandoms "<key>:<name>,…" — of the
     * fandom "originals" an original work —, the numbers it states of the work "<key>=<number>;…", the release the work
     * is at, and of a site naming its authors the authors "<key>:<name>,…". What a tag means it answers at [describe]
     * of the tag. Its host is "<id>.example": the scenarios whose models are of their own works alone have a site of
     * their own, the one application of the tests ([BaseTest]) holding them all.
     */
    class SiteSource(
        override val id: String = ID,
        override val contentType: String = Books.ID,
        private val numbers: List<NumberDef> = emptyList(),
        /** Whether the site names the works' authors ([Books.AUTHOR]). */
        private val authored: Boolean = false,
        /**
         * Whether its line of characters and pairings is the standard field of them ([Books.PAIRINGS]), as ficbook's:
         * read by the ways of reading the cast, the values it names the site's word on the work.
         */
        private val castLine: Boolean = false,
    ) : Source {
        companion object {
            /** The site of every class of the tests but those of a site of their own. */
            const val ID = "site"

            const val DESCRIBE = "https://site.example/tags/"

            fun describe(tag: String) = "$DESCRIBE$tag"

            /** A page of a tag's other names: "<name>,<name>", the tag in the address. */
            const val SYNONYMS = "https://site.example/synonyms/"

            /**
             * A series' page: "<title>|<description>|<id>,<id>", its every work in order, the series in the address.
             */
            const val SERIES = "https://site.example/series/"
        }

        override val homepage = "https://$id.example"
        /** The columns of its texts in the item's row. */
        override val migrations = listOf("classpath:db/test-sites")

        /** Whether its reader fails on every page, as on a form of the site's pages it does not know: a scenario's. */
        @Volatile var failing = false

        /** The site's pages of what a tag means, of a tag's other names and of a series, by their address. */
        private val describes = "$homepage/tags/"
        private val synonymsOf = "$homepage/synonyms/"
        private val seriesOf = "$homepage/series/"
        /**
         * A page of a value of a facet — a fandom, a tag — as AO3's of its tags: "<synonym>,…|<parent>,…|<child>,…",
         * the keys of the values its site says are other names of it (some of them), of those right above it (all) and
         * of some of those right under it; "<facet>/<key>" after it in the address.
         */
        private val wordsOf = "$homepage/words/"

        /** A character's tag on the site, as the catalogue states it. */
        override val catalogueProperties = mapOf("fake" to setOf("P1"))
        override val schema =
            SourceSchema(
                facets =
                    listOf(
                        // The site's tags: its word, the examples of the work's tags
                        Books.TAG.asFacet(),
                        if (castLine) Books.PAIRINGS.asFacet("pairing")
                        else FacetDef("pairing", infer = true, original = "pairings"),
                        FacetDef("series", role = FacetRole.SERIES),
                        // A fandom of a dump given by its name alone: "named-<name>"
                        Books.FANDOM.asFacet("fandom", byName = "named-"),
                    ) + listOfNotNull(Books.AUTHOR.asFacet(byName = "name:").takeIf { authored }),
                texts =
                    listOf(
                        TextDef("annotation", block = "text:annotation"),
                        TextDef("pairings", searchByMeaning = true),
                    ),
                numbers = numbers,
                universeLine = "pairings",
            )
        override val pageDownload: PageDownload? = null

        override val catalogueJobs: CatalogueJobs? = null
        override val capturePatterns = listOf(Regex("${Regex.escape(homepage)}/(work|tags|synonyms|series|words)/.*"))

        override fun itemUrl(siteId: String) = "$homepage/work/$siteId"

        override fun siteIdOf(url: String) =
            Regex("^${Regex.escape(homepage)}/work/([^/?#]+)").find(url)?.groupValues?.get(1)

        override val pageDecor =
            PageDecor(
                panelAfter = "h1",
                facets = listOf(FacetDecor(Books.TAGS.key, after = ".tags")),
                cards = CardDecor(".card", "a.title"),
            )

        /** What a tag means, asked of the site by its address of the tag: the answer is the description itself. */
        override fun describing(facet: String, tags: List<String>): List<WantedPage> =
            if (facet != "tag") emptyList() else tags.map { WantedPage("$describes$it", mapOf("tag" to it)) }

        override fun capture(page: CapturedPage, context: SourceContext): List<Long> =
            when {
                failing -> error("a form of the page the reader does not know")
                page.url.startsWith(synonymsOf) -> {
                    synonyms(page, context)
                    emptyList()
                }
                page.url.startsWith(describes) -> {
                    description(page, context)
                    emptyList()
                }
                page.url.startsWith(seriesOf) -> series(page, context)
                page.url.startsWith(wordsOf) -> {
                    words(page, context)
                    emptyList()
                }
                else -> listOf(work(page, context))
            }

        /** A series' page: the series and its every work written in order; the works. */
        private fun series(page: CapturedPage, context: SourceContext): List<Long> {
            val (title, description, sites) = page.html.split('|')
            val named = sites.split(',').filter { it.isNotBlank() }
            val ids = context.items.idsOf(named)
            val works = named.mapNotNull { ids[it] }
            context.items.keepSeries(
                SeriesData(
                    page.url.removePrefix(seriesOf),
                    page.url,
                    title,
                    description,
                    works = works.map { SeriesWork(it) },
                    whole = true,
                )
            )
            return works
        }

        /** A value's page: some of its other names, every value right above it, some right under it. */
        private fun words(page: CapturedPage, context: SourceContext) {
            val (facet, key) = page.url.removePrefix(wordsOf).split('/', limit = 2)
            val (synonyms, parents, children) =
                page.html.split('|').map { line -> line.split(',').filter { it.isNotBlank() } }
            val items = context.items
            if (synonyms.isNotEmpty())
                items.setFacetValueSynonyms(facet, mapOf(key to synonyms.associateWith { it }), whole = false)
            items.setFacetValueParents(facet, mapOf(key to parents))
            if (children.isNotEmpty())
                items.setFacetValueParents(facet, children.associateWith { listOf(key) }, whole = false)
        }

        /** A page of a tag's other names: each a tag of its own of the same thing. */
        private fun synonyms(page: CapturedPage, context: SourceContext) {
            val names = page.html.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            context.items.setFacetValueSynonyms(
                "tag",
                mapOf(page.url.removePrefix(synonymsOf) to names.associateBy { it.lowercase() }),
            )
        }

        /** The site's answer of what a tag means: the description itself, none when blank. */
        private fun description(page: CapturedPage, context: SourceContext) {
            page.html
                .trim()
                .takeIf { it.isNotEmpty() }
                ?.let {
                    context.items.describeFacetValues(
                        "tag",
                        mapOf(page.url.removePrefix(describes) to it),
                    )
                }
        }

        /** A work's page, written; its number. */
        private fun work(html: CapturedPage, context: SourceContext): Long {
            val page =
                SitePage.read(html.html)
                    .only(
                        "title",
                        "tags",
                        "annotation",
                        "pairings",
                        "series",
                        "fandoms",
                        "numbers",
                        "version",
                        "authors",
                    )
            val site = SitePage.workOf(html.url)
            val id =
                context.items
                    .upsert(
                        ItemHead(
                            site,
                            itemUrl(site),
                            page["title"],
                            version = page["version"],
                            updatedAt = Instant.parse("2026-01-01T00:00:00Z"),
                        ),
                        html.capturedAt,
                    )
                    .id
            val items = context.items
            items.setFacet(id, "tag", page.list("tags").map { FacetValue(it, it.replaceFirstChar(Char::uppercase)) })
            page["series"]
                .takeIf { it.isNotBlank() }
                ?.let { items.setFacet(id, "series", listOf(FacetValue(it.lowercase(), it))) }
            fandoms(id, page.named("fandoms"), items)
            page["numbers"]
                .takeIf { it.isNotBlank() }
                ?.let { line ->
                    items.setNumbers(
                        id,
                        line.split(';').associate { it.substringBefore('=') to it.substringAfter('=').toDouble() },
                    )
                }
            val pairings = page["pairings"]
            items.setFacet(
                id,
                "pairing",
                pairings.split(", ").filter { it.isNotBlank() }.map { FacetValue(it.lowercase(), it) },
            )
            val authors = page.named("authors")
            check(authored || authors.isEmpty()) { "the site ${this.id} names no authors" }
            if (authors.isNotEmpty()) items.setFacet(id, Books.AUTHOR.key, authors)
            items.setTexts(id, mapOf("annotation" to page["annotation"], "pairings" to pairings))
            return id
        }

        /** The site's [fandoms] "<key>:<name>" of the work [id], none of an empty line; of "originals" an original. */
        private fun fandoms(id: Long, values: List<FacetValue>, items: ItemStore) {
            if (values.isEmpty()) return
            items.setFacet(id, "fandom", values)
            val original = values.all { it.key == "originals" }
            items.setFacet(
                id,
                UniverseFacets.KIND,
                listOf(FacetValue(if (original) UniverseFacets.ORIGINAL else UniverseFacets.FANFICTION)),
            )
        }

        /**
         * Of a line of friends ("Space Pilot & Captain"), every name the catalogue states as its tag of one character
         * alone: a main character. Of a fandom, the universe the catalogue states its name the tag of, one alone.
         */
        override fun draft(facets: Map<String, List<FacetValue>>, lookup: CatalogueLookup): List<LayerDraft> =
            facets["pairing"]
                .orEmpty()
                .mapNotNull { it.name }
                .filter { " & " in it }
                .flatMap { line ->
                    line.split(" & ").mapNotNull { name ->
                        lookup.characters("fake", "P1", name).singleOrNull()?.let {
                            LayerDraft(UniverseFacets.CHARACTERS, it, name)
                        }
                    }
                } +
                facets["fandom"].orEmpty().mapNotNull { f ->
                    val name = f.name ?: f.key
                    lookup.universes("fake", "P1", name).singleOrNull()?.let {
                        LayerDraft(UniverseFacets.UNIVERSE, it, name)
                    }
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

        override fun encode(texts: List<String>, kind: TextKind): List<FloatArray?> = texts.map { text ->
            val v = FloatArray(dim)
            Regex("\\p{L}+").findAll(text.lowercase()).forEach { w ->
                v[Math.floorMod(w.value.take(5).hashCode(), dim)] += 1f
            }
            val n = sqrt(v.sumOf { it.toDouble() * it }).toFloat()
            if (n == 0f) null else FloatArray(dim) { v[it] / n }
        }

        override fun encodeWindows(texts: List<String>): List<List<FloatArray>> =
            encode(texts).map { listOfNotNull(it) }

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
