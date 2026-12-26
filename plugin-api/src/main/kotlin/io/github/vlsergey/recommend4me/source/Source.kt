package io.github.vlsergey.recommend4me.source

import io.github.vlsergey.recommend4me.cast.CastHabit
import io.github.vlsergey.recommend4me.universe.CatalogueLookup
import io.github.vlsergey.recommend4me.universe.LayerDraft
import java.time.Instant

/** How a source gets its items. */
enum class SourceMode {
    /** The whole catalogue, resumable: hours or days of requests to the site. */
    SCRAPE_ALL,

    /** What is new since the last time. */
    UPDATES,

    /**
     * The pages the user opens in the browser, sent by the extension: the application itself requests nothing from the
     * site.
     */
    BROWSER,

    /**
     * One work's page downloaded by the application when the user asks for it ([Source.pageDownload]): no catalogue, no
     * job.
     */
    PAGE,
}

/** The jobs that go on after a restart till they end: a pass over the whole of a catalogue. */
val SourceMode.resumable: Boolean
    get() = this == SourceMode.SCRAPE_ALL

/** Whether the application downloads a work's page itself, on the user's press ([Source.pageDownload]). */
val Source.downloadsPages: Boolean
    get() = pageDownload != null

/**
 * The ways the source gets its items, told by what it has (owner, 2026-12-03: the core checks no flag of a capability):
 * the pages the browser sends, every source's; [SourceMode.PAGE] of a source with a [Source.pageDownload]; the jobs its
 * [Source.catalogueJobs] run.
 */
val Source.modes: Set<SourceMode>
    get() = buildSet {
        add(SourceMode.BROWSER)
        if (pageDownload != null) add(SourceMode.PAGE)
        catalogueJobs?.let { addAll(it.modes) }
    }

/**
 * A work's page downloaded again by the application ([SourceMode.PAGE]) — on the user's press of the button of a single
 * item alone: never on its own, a grade given or a page seen asks the site for nothing (user, 2026-11-13). The site is
 * asked politely, one request at a time with a pause between, under a user agent that says what asks; a site asking to
 * wait (429) an error.
 */
fun interface PageDownload {
    /** The page of the item [itemId] downloaded and read now; false of a page the site has no more (404). */
    fun refresh(itemId: Long, context: SourceContext): Boolean
}

/** The jobs a source runs over the site's catalogue in the background. */
interface CatalogueJobs {
    /** The jobs it runs: [SourceMode.SCRAPE_ALL], [SourceMode.UPDATES] or both. */
    val modes: Set<SourceMode>

    /** Runs a job of [mode], one of [modes], to its end, cancelled or failed. */
    fun scrape(mode: SourceMode, context: SourceContext, job: Job)

    /**
     * How far the whole catalogue is loaded ([SourceMode.SCRAPE_ALL]): what it is doing and how much of it is done,
     * across restarts; null — it is not loaded so. Read of what the job wrote as it went ([Job.setState]), never
     * counted of the items: it is asked at every reading of the jobs (owner, 2026-11-30: "the requests of the status
     * cannot do operations that count the works in the database").
     */
    fun scrapeProgress(context: SourceContext): ScrapeProgress?
}

/**
 * A site the works come from. Implemented by a plugin and declared as a Spring bean.
 *
 * Everything a source learns it writes through the [SourceContext] it is handed: the generic data of its items into the
 * application's tables, anything else into tables of its own ([migrations]) in the same source database. The pages the
 * browser sends it are its [BrowserTracking], how its pictures are downloaded its [SitePictures].
 *
 * HOW A SITE IS ADDED — everything a new source needs is told here and by the interfaces it names; no other source is a
 * pattern to read:
 * - **Its module**: `plugins/source-<name>`, listed in `settings.gradle.kts`, its build file applying the plugin
 *   `recommend4me.addon` and `testImplementation(testFixtures(project(":plugin-api")))`. The source is a bean of a
 *   Spring `@AutoConfiguration` of its own, named in its `META-INF/spring/
 *   org.springframework.boot.autoconfigure.AutoConfiguration.imports`; the application finds every plugin by them.
 * - **Its words**: `i18n/<id>.<language>.json` among its resources, every language of
 *   [I18nKeys.LANGUAGES][io.github.vlsergey.recommend4me.i18n.I18nKeys.LANGUAGES], with every key
 *   [I18nKeys.requiredKeys][io.github.vlsergey.recommend4me.i18n.I18nKeys.requiredKeys] names — its title and short
 *   title, its own facets, numbers, texts, settings, its reviews and parts; the test fixture `Translations.problems`
 *   checks them.
 * - **Its [schema]**: the content type's standard facets and numbers first — a site's field the standard one means
 *   (`Books.AUTHOR`, `Books.FANDOM`, `Books.STATUS`, `Books.DIRECTION`, `Books.PAIRINGS`, `Books.PARTS`,
 *   `StandardNumbers.VIEWS`, `StandardNumbers.LIKES`, `StandardLanguages.LANGUAGE`) declared by its `asFacet`/
 *   `asNumber`, its values mapped onto the standard's. The site's age rating is kept in the site's own word — a facet
 *   of its own, "18+" or "Mature" — and `AgeRating.SITE` told of it (`AgeRating.toldBy`, `AgeRating.toldAlways`); a
 *   site stating the standard's steps themselves keeps them as `AgeRating.SITE` itself. The site's own tags are one
 *   facet, `Books.TAG.asFacet(…)`: the tags bound to the application's normalized tags — and by the normalized tags the
 *   user forbids to import, the application keeps a work out as [SourceContext.items] writes its tags; a source keeps
 *   out nothing by content itself, and names no tag to keep out in its code. The kind of a work's universe (fan fiction
 *   or original) is `UniverseFacets.KIND`, told by the facet [SourceSchema.kindFrom] names; the site's line of
 *   characters and pairings a text [SourceSchema.universeLine] names, read by its [castHabit].
 * - **Its ways of getting items** ([modes], told by what it has): the pages the browser sends, every source's —
 *   [capturePatterns], [capture], [siteIdOf] and a [pageDecor], every selector of it matching the pages; a
 *   [pageDownload], on the user's press alone; [catalogueJobs] over the whole catalogue or its updates.
 * - **Its items**: an id stable, of the site's own number, fit to stand in an address's path (no "/"); written as
 *   [ItemStore] tells — a page says only what it shows. WHAT THE SCREEN DOES NOT SHOW IS NOT WRITTEN, NOR DOWNLOADED
 *   (user, 2026-11-13): no page fetched on its own, the one download [pageDownload] the user presses for; what the
 *   site's own words mean that the code knows — a legend of its codes — may name what a page shows. The pages kept are
 *   read again when they are marked unread, not by a version of the way of reading them ([BrowserTracking.capture]).
 * - **No value picked out of a free text** (user, 2026-11-13): what the authors and the readers write as they please —
 *   a description, a note, a chapter, a review — is kept whole as a text, never parsed for values by captions, words or
 *   separators found in it, of any site. The choice of tags and marks out of the descriptions is made by the models
 *   trained description → tags: so no heuristic algorithm of parsing such a text is made. A line the site itself makes
 *   by its own template ("Rated: T - English - Romance - Words: 1,234 - Status: Complete") is no free text: its parts
 *   are read by the template's captions and order — the page's own elements first, where it has them.
 * - **Its tests**: the site's pages kept under `src/test/resources/pages`, every prose text of them — descriptions,
 *   chapters, notes, reviews — replaced by placeholder text (Lorem ipsum) and people's names neutral, scripts gone: the
 *   markup is the site's, the words are not; read into a `MemorySourceContext`. A test of the words (`Translations`),
 *   of every page read, and of the [pageDecor] against the pages kept.
 */
interface Source : BrowserTracking, SitePictures {
    /**
     * Stable: the name of the source's folder, of its databases and the first half of every item key; and the namespace
     * of its words, which the plugin carries in every language of the interface
     * ([I18nKeys][io.github.vlsergey.recommend4me.i18n.I18nKeys]) — its title among them.
     */
    val id: String

    /** The content type the source's works belong to: `games`, `books`. */
    val contentType: String

    val homepage: String

    val schema: SourceSchema

    /**
     * Flyway locations of the source's own tables in its source database, e.g. `classpath:db/f95zone`. They are
     * migrated with a history table of their own. Every source says its own, none of none.
     */
    val migrations: List<String>

    val settings: List<SettingDef>
        get() = emptyList()

    /** The page of the item the site names [siteId] on the site. */
    fun itemUrl(siteId: String): String

    /**
     * The page of a part of the item the site names [siteId] — a chapter — on the site, [partId] as the source keeps it
     * ([PartData.id]): where a passage of its text is read in place. The item's own page of a source whose parts have
     * none of their own.
     */
    fun partUrl(siteId: String, partId: String): String = itemUrl(siteId)

    /**
     * Where the site gives the whole text of the item it names [siteId] as one file — none of a site that gives none.
     * The extension offers it on the item's page: a press has the user's browser ask the address with the user's login
     * — a zip opened, its first file taken — and send the answer as the page of that address, which the source splits
     * into the item's parts ([BrowserTracking.capture]).
     */
    fun wholeTextUrl(siteId: String): String? = null

    /**
     * The page of a value of the source's [facet] on the site, [key] and [name] as the source wrote them
     * ([FacetValue]): of an author, the author's own page, else the site's search of the works by them; of a series,
     * the series' own page; null when the site has none.
     */
    fun valueUrl(facet: String, key: String, name: String): String? = null

    /**
     * The author of the site whose own page [url] is — the key of the value of the source's facet of the authors that
     * names them — or null when the address is no author's page of this site. Asked of every source of an address
     * another site's author lists as a place of theirs ([SourceContext.authorPlaces]): the author there is the same
     * person.
     */
    fun authorOf(url: String): String? = null

    /**
     * The site's id of the item a page of the site is about — a work's page, a chapter of it, its reviews — or null
     * when the address is not one item's. The extension shows the item's panel on such a page, and a card linking to it
     * gets the item's prediction.
     */
    fun siteIdOf(url: String): String? = null

    /** The user's own actions on the site the source reads ([SiteSignals]). */
    val signals: List<SignalDef>
        get() = emptyList()

    /** The messages its jobs may leave the user ([Job.message]), by their keys: their words are among the source's. */
    val messages: Set<String>
        get() = emptySet()

    /**
     * The statements of the catalogues of universes the source wants of every character, by the catalogue's id:
     * `"wikidata" to setOf("P8419")` — a character's tag on Archive of Our Own. The characters of every universe are
     * asked for with them
     * ([UniverseCharacter.properties][io.github.vlsergey.recommend4me.universe.UniverseCharacter.properties]).
     */
    val catalogueProperties: Map<String, Set<String>>
        get() = emptyMap()

    /**
     * The values of the application's layer the source drafts of a work from its own values on the site ([facets]: the
     * site's facet to its values, keys and names as written) through the dictionary ([lookup]): the characters its tags
     * name, their pairings, its universes. Only what matches exactly one value of the dictionary; none of a source that
     * drafts nothing.
     */
    fun draft(facets: Map<String, List<FacetValue>>, lookup: CatalogueLookup): List<LayerDraft> = emptyList()

    /**
     * How the site's authors usually write its line of characters and pairings ([CastHabit]): the fan sites' habit —
     * the names of a pairing by "/" ([CastHabit.SLASH]) — unless the site says its own.
     */
    val castHabit: CastHabit
        get() = CastHabit.SLASH

    /** How the extension marks the site's pages up; null — it does not: every source says its own. */
    val pageDecor: PageDecor?

    /**
     * How the application downloads a work's page on the user's press; null — it does not: every source says its own.
     */
    val pageDownload: PageDownload?

    /** The jobs over the site's catalogue; null — none: every source says its own. */
    val catalogueJobs: CatalogueJobs?

    // --- Background work of its own ---

    /**
     * Called once the application is up: a source may begin background work of its own here (the reviews of f95zone),
     * by the application's background ([SourceContext.inBackground]) — never a thread of its own —, until [stop].
     */
    fun start(context: SourceContext) {}

    /** Called when the application stops. */
    fun stop() {}
}

/**
 * How far a scrape of the whole catalogue has got: [stage] — what it does now or would do next ("feed", "details");
 * [done] of [total] in it; [complete] — the catalogue is loaded and only updates are left.
 */
class ScrapeProgress(val stage: String, val done: Int, val total: Int, val complete: Boolean)

/**
 * A request of the site the browser makes for a source ([Source.describing]): [url] asked, with [form] sent as the body
 * of a POST, or as a GET without one; what it answers is sent back as a captured page under [url] — its address, a
 * capture pattern of the source matches it.
 */
data class WantedPage(val url: String, val form: Map<String, String>? = null)

/** A page the browser sent: its address, the DOM as the user saw it, and when. */
class CapturedPage
@JvmOverloads
constructor(
    val url: String,
    val html: String,
    val capturedAt: Instant,
    /** A previously successful reading left no keys. Recover missing data without reverting later edits. */
    val rereading: Boolean = false,
)

/** A page contains data, but the parser cannot safely identify or attach it yet. Retry with its original date. */
class PageNotReady(message: String) : IllegalStateException(message)
