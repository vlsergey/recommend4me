package io.github.vlsergey.recommend4me.source

import java.time.Instant
import org.jooq.DSLContext

/** A source's own work begun in the background ([SourceContext.inBackground]): interrupted when it is to end. */
fun interface Begun {
    fun interrupt()
}

/** What the application hands a source to work with. */
interface SourceContext {
    /** The generic data of the source's items. */
    val items: ItemStore

    /** The source database, for the source's own tables. */
    val database: DSLContext

    val settings: SourceSettings

    /** The user's own actions seen on the site's pages. */
    val signals: SiteSignals

    /**
     * Keeps a page — a captured one, or one the source downloaded — read: read again when it is marked unread, as the
     * source comes to read it otherwise ([BrowserTracking.capture]); a page kept again under the same address replaces
     * it.
     */
    fun keepPage(url: String, html: String, itemId: Long?)

    /** A downloaded page with the keys returned after parsing it, dated by the same capture as the parser saw. */
    fun keepPage(page: CapturedPage, itemId: Long?, keys: List<String>) = keepPage(page.url, page.html, itemId)

    /**
     * The places on the web an author's own page on the site lists as theirs — "Места в сети" of fanfics.me: the
     * addresses of their pages on other sites, as the page shows them — in place of those it listed before; an empty
     * list of a page showing none. [author] is the key of the value of the source's facet of the authors. An address
     * that is an author's page of another source ([Source.authorOf]) makes the two one author.
     */
    fun authorPlaces(author: String, urls: List<String>)

    /**
     * How many works the site gives its author [author] — the key of the value of the source's facet of the authors —
     * of every role, as the author's page showed last: kept with the site's author, told against the works the source
     * keeps of them ([PageDecor.authorCounts]).
     */
    fun authorWorks(author: String, counts: Map<AuthorRole, Int>)

    /** The items the user has graded, any version, by their numbers: a scrape reads their pages first. */
    fun gradedItems(): Set<Long>

    /**
     * The items [ids] in the order the user wants them worked on: the graded, then by prediction, then the newest —
     * read by their numbers, a source's queue ordered so, never every item read to pick from.
     */
    fun inOrder(ids: Collection<Long>): LongArray

    /** A value the source's jobs keep across restarts ([Job.state]), read outside of a job. */
    fun jobState(key: String): String?

    /**
     * The source's own [task] begun by the application's background, named [name] — never a thread of the source's own:
     * in the application a thread of it, in the tests held till a test runs it. It ends as the task returns; the
     * source's [Source.stop] ends it, interrupting it by what is given back if it waits.
     */
    fun inBackground(name: String, task: () -> Unit): Begun
}

/** Settings of one source, kept by the application. */
interface SourceSettings {
    fun get(key: String): String?

    fun set(key: String, value: String?)
}

/**
 * The user's own actions on the site, as its pages show them — liked, in the library on a shelf, read to some chapter,
 * bookmarked. Kept with the user's grades, never with the scrape; shown, and never read by the model: they are the
 * user's verdict on the work ([SignalDef]).
 */
interface SiteSignals {
    /** Sets the [signal] of the item [itemId] to [value]; null takes it away. */
    fun setSignal(itemId: Long, signal: String, value: String?)
}

/**
 * The generic data of a source's items, written by the source, read by the application.
 *
 * A PAGE SAYS ONLY WHAT IT SHOWS: a parser writes what it found, and an empty list, a null or a blank only for what the
 * page shows to be empty — a block the work's header has not. A block it could not find, a page that is not the work's
 * (an error page answered with 200, a changed markup), says nothing: nothing of it is written, as nothing is known to
 * be gone.
 *
 * AN ITEM IS NAMED BY ITS NUMBER — the primary key of the table `item` of the source's database, `internal_id`, given
 * by [upsert] —, never by the site's id ([ItemHead.siteId], [StoredItem.siteId], the column `site_id`): a site may
 * change its ids, the number stays. The site's id is what the source reads of a page and makes addresses of
 * ([Source.itemUrl]); [idOf] and [idsOf] tell the number of it.
 *
 * Its items' facets are its [ItemFacetStore], their reviews its [ItemReviewStore], the parts of their text its
 * [ItemPartStore], the series they are parts of its [ItemSeriesStore].
 */
interface ItemStore : ItemNumbers, ItemFacetStore, ItemReviewStore, ItemPartStore, ItemSeriesStore {
    /** Creates or updates an item: its number, and whether it is new or its version changed. */
    fun upsert(item: ItemHead, now: Instant): Upserted

    /**
     * The site's own page at [checkedAt]. A null [reason] means the work was read there again. A card, a chapter, a
     * login challenge or a failed request says nothing about availability.
     */
    fun availability(itemId: Long, reason: Unavailable?, checkedAt: Instant)

    fun find(itemId: Long): StoredItem?

    /**
     * The item kept no more, with everything of it — its texts, parts and reviews, the user's grades and answers, what
     * the models made of it — as when the user removes a work: what the source will not keep. Seen again, it is a work
     * never seen. Nothing of an item not kept.
     */
    fun remove(itemId: Long)

    fun count(): Int

    /** The newest [ItemHead.updatedAt] of the catalogue. */
    fun latestUpdate(): Instant?

    /** Sets numbers of the item; a null takes one away. Numbers not named stay. */
    fun setNumbers(itemId: Long, numbers: Map<String, Double?>)

    /** Sets texts of the item; a null or blank takes one away. Texts not named stay. */
    fun setTexts(itemId: Long, texts: Map<String, String?>)

    /**
     * The item's pictures as the site lists them now, position 0 the cover. A picture whose address changed is a new
     * picture: its files and vector are forgotten.
     */
    fun setPictures(itemId: Long, urls: List<String?>)
}

/**
 * THE NUMBERS OF A SOURCE'S ITEMS BY THE SITE'S IDS OF THEM, and back: a page names a work by the site's id, everything
 * else by its number ([ItemStore.upsert]). A part of [ItemStore].
 */
interface ItemNumbers {
    /** The number of the item the site names [siteId]; null of one not kept. */
    fun idOf(siteId: String): Long?

    /** The numbers of the items the site names [siteIds], by the site's id; one not kept left out. */
    fun idsOf(siteIds: Collection<String>): Map<String, Long>
}

/**
 * THE FACETS OF A SOURCE'S ITEMS — the values the site gives each, and what it says of the values themselves: their
 * names, descriptions and synonyms. A part of [ItemStore], written as a page says it.
 */
interface ItemFacetStore {
    /** Replaces the item's values of one facet. */
    fun setFacet(itemId: Long, facet: String, values: List<FacetValue>)

    /** The names of facet values the items name by key; a name given before is replaced. */
    fun nameFacetValues(facet: String, names: Map<String, String>)

    /**
     * What the site says the facet's values mean — a tag's own page describing it — by key; a description given before
     * is replaced.
     */
    fun describeFacetValues(facet: String, descriptions: Map<String, String>)

    /**
     * What the site said the facet's values [keys] mean, by key — of those it was read of: a blank one the site's page
     * showing none.
     */
    fun facetDescriptions(facet: String, keys: Collection<String>): Map<String, String>

    /**
     * The other names the site gives facet values — the synonyms of a tag of ficbook — by the value's key: each synonym
     * (its key to its name) a value of its own, named, and the same thing as the value — a site's tag bound to the tag
     * the value is. [whole]: the synonyms given are every synonym of the values, those given before replaced; not — a
     * page listing some of them, AO3's three hundred most used —, added to theirs.
     */
    fun setFacetValueSynonyms(facet: String, synonyms: Map<String, Map<String, String>>, whole: Boolean = true)

    /**
     * The values the site puts facet values under — the metatags of a tag of AO3 — by the value's key: the keys of the
     * values above it. [whole]: every value above each, those given before replaced, a value given none under none; not
     * — a page of the value above listing those under it —, added to theirs.
     */
    fun setFacetValueParents(facet: String, parents: Map<String, Collection<String>>, whole: Boolean = true)

    /**
     * The site's fandoms its tags are of, as the site says them — AO3's page of a tag lists them among its "Parent
     * tags": of each tag (a key of the source's facet of tags) every fandom it is of (keys of its facet of fandoms),
     * those given before replaced, a tag given none of none. A tag of the application is of the universes the fandoms
     * of its sites' tags are bound to, each said by its site.
     */
    fun setTagFandoms(fandoms: Map<String, Collection<String>>)

    /** The keys of the item's values of every facet. */
    fun facets(itemId: Long): Map<String, List<String>>

    /**
     * The items that have any of the values [keys] of the [facet], each with every key of its own of the facet: by the
     * index of the values, never every item's values read.
     */
    fun keysOfItemsWith(facet: String, keys: Collection<String>): Map<Long, List<String>>

    /**
     * A page of the values of the [facet] the items have, the most items first, then by the key — [limit] of them from
     * the [offset] —, each with how many items have it: chosen and counted in the database.
     */
    fun valuesByUses(facet: String, offset: Int, limit: Int): List<Pair<String, Int>>
}

/** THE REVIEWS OF A SOURCE'S ITEMS, as the site shows them ([ReviewData]). A part of [ItemStore]. */
interface ItemReviewStore {
    /** Stores reviews of the item, a known one updated; none is deleted. */
    fun saveReviews(itemId: Long, reviews: List<ReviewData>)

    fun reviewIds(itemId: Long): Set<String>

    /** The texts of the item's stored reviews, by id: a review read whole is not replaced by its excerpt. */
    fun reviewContents(itemId: Long): Map<String, String>
}

/** THE PARTS OF THE TEXT OF A SOURCE'S ITEMS — its chapters ([PartData]). A part of [ItemStore]. */
interface ItemPartStore {
    /**
     * Stores parts of the item's text, a known one updated; none is deleted. [whole] — the [parts] are every part the
     * site lists of the item now, its table of contents read whole: a part kept and not among them is marked taken off
     * the site, its text kept but no longer the work's, and a part named again is the work's again (owner, 2026-11-20:
     * "the chapters of the work became fewer, but the application does not follow it").
     */
    fun saveParts(itemId: Long, parts: List<PartData>, whole: Boolean = false)

    /** The parts of the item: id to whether its text is kept. */
    fun parts(itemId: Long): Map<String, Boolean>

    /**
     * The table of contents of the item as kept: the parts its site names now, in their order, a part taken off the
     * site left out — what a text of the whole work, a book downloaded, is split by into its parts.
     */
    fun contents(itemId: Long): List<PartHead>
}

/**
 * THE SERIES OF A SOURCE'S ITEMS — a site's cycle of works, as its own page says it ([SeriesData]), and the place of a
 * work in it. A part of [ItemStore]. A work's series as the work's page or card names it is the value of its facet of
 * the role [FacetRole.SERIES], written as any facet: the application makes the work a work of that series too.
 */
interface ItemSeriesStore {
    /**
     * What a series' page — or a list of an author's series — says of it: a series known updated, a field the page does
     * not show kept as it was. Its works in the order listed, each in the series; a series listed whole
     * ([SeriesData.whole]) has no other: a work no longer listed is taken out of it.
     */
    fun keepSeries(series: SeriesData)

    /** The item's [position] in the series [key] — "#3", "Part 3 of" — as the work's own page tells it. */
    fun placeInSeries(itemId: Long, key: String, position: Int)
}

/**
 * What a site says of one of its series: its [key] — the key of the value of the facet of the role [FacetRole.SERIES]
 * that names it — and its page. Of [title], [description], [status], [begunAt] and [updatedAt] a null is a field the
 * page does not show, kept as it was; a blank [description] is one the page shows to be none. [status]: the key of a
 * standard status of the works ([io.github.vlsergey.recommend4me.contenttype.Books.Status]): of a series of a frozen
 * work, frozen; else of an unfinished one, in progress; else finished.
 */
data class SeriesData(
    val key: String,
    val url: String,
    val title: String? = null,
    val description: String? = null,
    val status: String? = null,
    val begunAt: Instant? = null,
    val updatedAt: Instant? = null,
    /** Its works in the order of the page. */
    val works: List<SeriesWork> = emptyList(),
    /** Whether [works] are every work of the series: a page of a list of several, or a list cut short, is not. */
    val whole: Boolean = false,
)

/**
 * A work of a series as its page lists it: the item, and its number in the series when the page tells it ("1.", "Part 3
 * of"); of none, its place in a list [SeriesData.whole] is its order there.
 */
data class SeriesWork(val itemId: Long, val position: Int? = null)

/** What every item has: the site's id of it [siteId] among them. */
data class ItemHead(
    val siteId: String,
    val url: String,
    val title: String,
    /** The release the item is at; the same for an item without versions. */
    val version: String = "",
    /** When the site says the item was last updated; null — unknown, the first time it is seen. */
    val updatedAt: Instant? = null,
)

/** What [ItemStore.upsert] did: the item's [id] — its number — and whether it is new or its version [changed]. */
data class Upserted(val id: Long, val changed: Boolean)

/** Why a site no longer shows a known work. A missing page alone is no evidence of deletion. */
enum class Unavailable {
    NOT_FOUND,
    GONE,
    HIDDEN,
}

/** An item kept: its number [id] and the site's id of it [siteId]. */
data class StoredItem
@JvmOverloads
constructor(
    private val id: Long,
    val siteId: String,
    val url: String,
    val title: String,
    val version: String,
    val updatedAt: Instant,
    val firstSeenAt: Instant,
    val unavailable: Unavailable? = null,
)

/** A value of a facet: its stable key, and its name when the page shows one. */
data class FacetValue(val key: String, val name: String? = null)

/** An opinion of someone else about the item. */
data class ReviewData(
    /** Unique within the item. */
    val id: String,
    val author: String?,
    /** The reviewer's own grade, 1..5, when given. */
    val stars: Double?,
    val content: String,
    val postedAt: Instant?,
)

/** A part of an item's table of contents: its id, its place in the order, its title as kept. */
data class PartHead(val id: String, val position: Int, val title: String?)

/** A part of the item's text: a chapter. */
data class PartData(
    /** Unique within the item. */
    val id: String,
    /** The order of the parts; negative when the page does not tell it — a known part keeps its own. */
    val position: Int,
    val title: String?,
    /** The text; null when only the table of contents names the part. */
    val content: String?,
    val publishedAt: Instant? = null,
)
