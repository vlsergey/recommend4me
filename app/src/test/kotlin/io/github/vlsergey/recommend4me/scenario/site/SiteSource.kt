package io.github.vlsergey.recommend4me.scenario.site

import io.github.vlsergey.recommend4me.contenttype.Books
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
import io.github.vlsergey.recommend4me.source.TextRole
import io.github.vlsergey.recommend4me.source.WantedPage
import io.github.vlsergey.recommend4me.universe.CatalogueLookup
import io.github.vlsergey.recommend4me.universe.CharacterDraft
import io.github.vlsergey.recommend4me.universe.LayerDraft
import io.github.vlsergey.recommend4me.universe.PairingDraft
import io.github.vlsergey.recommend4me.universe.UniverseDraft
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import java.time.Instant

/**
 * A site whose pages of a work ([SitePage]) state its title, its tags to suggest, its annotation, its pairings the
 * application works out from the line the site writes them in, its series, its fandoms "<key>:<name>,…" — of the fandom
 * "originals" an original work —, the numbers it states of the work "<key>=<number>;…", the release the work is at, and
 * of a site naming its authors the authors "<key>:<name>,…"; a page of a work's chapters ([ChaptersPage]) their texts.
 * What a tag means it answers at its page of the tag, what a fandom is of at its page of the fandom. Its host is
 * "<id>.example": the scenarios whose models are of their own works alone have a site of their own, the one application
 * of the tests ([BaseTest][io.github.vlsergey.recommend4me.BaseTest]) holding them all.
 */
class SiteSource(
    override val id: String = ID,
    override val contentType: String = Books.ID,
    private val numbers: List<NumberDef> = emptyList(),
    /** Whether the site names the works' authors ([Books.AUTHOR]). */
    private val authored: Boolean = false,
    /**
     * Whether its line of characters and pairings is the standard field of them ([Books.PAIRINGS]), as ficbook's: read
     * by the ways of reading the cast, the values it names the site's word on the work.
     */
    private val castLine: Boolean = false,
    /** Whether its annotation is the work's description ([TextRole.DESCRIPTION]): what the duplicates compare. */
    private val described: Boolean = false,
) : Source {
    companion object {
        /** The site of every class of the tests but those of a site of their own. */
        const val ID = "site"

        /** What the site asks the catalogues of every character as it is installed. */
        val STATED = mapOf("fake" to setOf("P1"))
    }

    override val homepage = "https://$id.example"
    /** The columns of its texts in the item's row. */
    override val migrations = listOf("classpath:db/test-sites")

    /** Whether its reader fails on every page, as on a form of the site's pages it does not know: a scenario's. */
    @Volatile var failing = false

    /** A tag's page of what it means: the description itself, none when blank; the tag after it in the address. */
    private val describes = "$homepage/tags/"
    /**
     * A fandom's page of what it is of: the description itself, blank of a page saying nothing; the fandom after it in
     * the address.
     */
    private val fandomsOf = "$homepage/fandoms/"
    /** A page of a tag's other names: "<name>,<name>", the tag after it in the address. */
    private val synonymsOf = "$homepage/synonyms/"
    /**
     * A series' page: "<title>|<description>|<id>,<id>", its every work in order, the series after it in the address.
     */
    private val seriesOf = "$homepage/series/"
    /**
     * A page of a value of a facet — a fandom, a tag — as AO3's of its tags: "<synonym>,…|<parent>,…|<child>,…", the
     * keys of the values its site says are other names of it (some of them), of those right above it (all) and of some
     * of those right under it; "<facet>/<key>" after it in the address.
     */
    private val wordsOf = "$homepage/words/"

    /**
     * A character's tag on the site, as the catalogue states it; what a new version of the plugin asks for besides, as
     * a scenario says ([io.github.vlsergey.recommend4me.scenario.universe.EntrySteps]).
     */
    @Volatile override var catalogueProperties: Map<String, Set<String>> = STATED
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
                    TextDef(
                        "annotation",
                        block = "text:annotation",
                        role = TextRole.DESCRIPTION.takeIf { described },
                    ),
                    TextDef("pairings", searchByMeaning = true),
                ),
            numbers = numbers,
            universeLine = "pairings",
        )
    override val pageDownload: PageDownload? = null

    override val catalogueJobs: CatalogueJobs? = null
    override val capturePatterns =
        listOf(Regex("${Regex.escape(homepage)}/(work|tags|synonyms|series|words|fandoms)/.*"))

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
            page.url.startsWith(fandomsOf) -> {
                context.items.describeFacetValues("fandom", mapOf(page.url.removePrefix(fandomsOf) to page.html.trim()))
                emptyList()
            }
            page.url.startsWith(seriesOf) -> series(page, context)
            ChaptersPage.isOf(page.url) -> listOf(chapters(page, context))
            page.url.startsWith(wordsOf) -> {
                words(page, context)
                emptyList()
            }
            else -> listOf(work(page, context))
        }

    /** A page of a work's chapters: their texts kept, the chapters it names not every chapter of the work; the work. */
    private fun chapters(page: CapturedPage, context: SourceContext): Long {
        val site = siteIdOf(page.url) ?: error("no work of ${page.url}")
        val id = context.items.idOf(site) ?: error("the site ${this.id} has no work $site")
        context.items.saveParts(id, ChaptersPage.read(page.html))
        return id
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
                    "updated",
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
                        updatedAt = Instant.parse(page["updated"].ifBlank { "2026-01-01T00:00:00Z" }),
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
     * Of a line of friends ("Space Pilot & Captain") or of a romantic one ("Space Pilot/Space Captain"), every name the
     * catalogue states as its tag of one character alone: a main character; of a romantic line of two so found, their
     * pairing. Of a fandom, the universe the catalogue states its name the tag of, one alone.
     */
    override fun draft(facets: Map<String, List<FacetValue>>, lookup: CatalogueLookup): List<LayerDraft> =
        facets["pairing"].orEmpty().mapNotNull { it.name }.flatMap { lineDrafts(it, lookup) } +
            facets["fandom"].orEmpty().mapNotNull { f ->
                val name = f.name ?: f.key
                lookup.universes("fake", "P1", name).singleOrNull()?.let { UniverseDraft(it, name) }
            }

    private fun lineDrafts(line: String, lookup: CatalogueLookup): List<LayerDraft> {
        val romantic = '/' in line
        if (!romantic && " & " !in line) return emptyList()
        val found =
            line.split(if (romantic) "/" else " & ").mapNotNull { name ->
                lookup.characters("fake", "P1", name).singleOrNull()?.let { name to it }
            }
        val characters = found.map { (name, character) -> CharacterDraft(character, name) }
        return if (romantic && found.size == 2) characters + PairingDraft(found[0].second, found[1].second, line)
        else characters
    }
}
