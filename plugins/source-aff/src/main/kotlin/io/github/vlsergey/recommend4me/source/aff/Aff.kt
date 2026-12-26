package io.github.vlsergey.recommend4me.source.aff

import io.github.vlsergey.recommend4me.cast.CastHabit
import io.github.vlsergey.recommend4me.cast.SaidCast
import io.github.vlsergey.recommend4me.contenttype.AgeRating
import io.github.vlsergey.recommend4me.contenttype.Books
import io.github.vlsergey.recommend4me.contenttype.StandardNumbers
import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.CardDecor
import io.github.vlsergey.recommend4me.source.CatalogueJobs
import io.github.vlsergey.recommend4me.source.FacetDecor
import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.NumberDef
import io.github.vlsergey.recommend4me.source.NumberScale
import io.github.vlsergey.recommend4me.source.PacedSite
import io.github.vlsergey.recommend4me.source.PageContents
import io.github.vlsergey.recommend4me.source.PageDecor
import io.github.vlsergey.recommend4me.source.PageDownload
import io.github.vlsergey.recommend4me.source.PageSource
import io.github.vlsergey.recommend4me.source.ParsedPage
import io.github.vlsergey.recommend4me.source.SourceContext
import io.github.vlsergey.recommend4me.source.SourceSchema
import io.github.vlsergey.recommend4me.source.TextDef
import io.github.vlsergey.recommend4me.source.TextRole
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import java.time.Duration
import java.time.Instant
import org.springframework.web.client.RestClient

/**
 * adult-fanfiction.org — AFF, the Adult FanFiction archive: fan fiction and original writing for adults, in archives of
 * their own (a subdomain each: hp, anime, tv…). Read in the browser and seen by the extension — the cards of every
 * list, a work's chapter with its header, its reviews — and a work's chapters downloaded by the application itself when
 * the user presses for it: one work's pages, never a crawl of the catalogue, never on its own. What the screen does not
 * show is not written.
 *
 * A work is known by its card: what it is about, its tags, its days are on the card alone, the work's own page shows
 * its chapters.
 */
class Aff(http: RestClient) : PageSource {
    /** The site asked by the client of the sites (SiteClient), a request at a time, the pause of the settings apart. */
    private val pacedSite = PacedSite(http, USER_AGENT, PAUSE)

    override val id = ID
    override val contentType = "books"
    override val homepage = HOME
    override val pageDownload = PageDownload(::refresh)

    override val catalogueJobs: CatalogueJobs? = null

    override val schema =
        SourceSchema(
            facets =
                listOf(
                    Books.AUTHOR.asFacet(AUTHOR),
                    FacetDef(ARCHIVE, searchWeight = 0.3f),
                    Books.FANDOM.asFacet(FANDOM),
                    // The work's place in the archive's tree of categories as written, whole: the fandom, the kind of
                    // relationships and the pairing are read out of it
                    FacetDef(CATEGORY, searchWeight = 0.4f),
                    // The site's rating in its own word, and the steps of the scale it lets
                    FacetDef(RATING, feature = false, single = true),
                    AgeRating.SITE.asFacet(told = AgeRating.toldBy(RATING, AffFields.RATINGS)),
                    Books.DIRECTION.asFacet(DIRECTION),
                    Books.STATUS.asFacet(STATUS),
                    Books.TAG.asFacet(TAG),
                    Books.PAIRINGS.asFacet(PAIRING),
                ),
            numbers =
                listOf(
                    Books.PARTS.asNumber(PARTS),
                    StandardNumbers.VIEWS.asNumber(VIEWS),
                    // The readers' recommendations are the site's likes: one number with every site's
                    StandardNumbers.LIKES.asNumber(RECOMMENDED),
                    NumberDef(REVIEWS, NumberScale.LOG),
                    NumberDef(READING, NumberScale.LOG),
                ),
            texts =
                listOf(
                    TextDef(ANNOTATION, block = "text:annotation", searchWeight = 0.6f, role = TextRole.DESCRIPTION),
                    TextDef(PAIRINGS_LINE, searchWeight = 0.7f),
                ),
            reviews = true,
            parts = true,
            universeLine = PAIRINGS_LINE,
            // The archive of the original writing tells a work is no fan fiction
            kindFrom = ARCHIVE,
        )

    override val capturePatterns =
        listOf(
            Regex("https://(?!www\\.|www2\\.|members\\.|adsys\\.)[a-z0-9]+\\.adult-fanfiction\\.org(/.*)?"),
            Regex("https://members\\.adult-fanfiction\\.org/profile\\.php\\?.*"),
        )

    // The container already holds a loading message when the browser first sends an author's page.
    override val lateBlocks = listOf("#stories-container ${AffProfiles.CARD}")

    override fun itemUrl(itemId: String): String = workUrl(itemId)

    /** A chapter's page, by its number in the work. */
    override fun partUrl(itemId: String, partId: String) = "${itemUrl(itemId)}&chapter=$partId"

    /** The plugin's own table of the categories ([AffCategories]). */
    override val migrations = listOf("classpath:db/aff")

    override val settings
        get() = listOf(pacedSite.setting)

    /** The categories' pages kept, of the source's database: known once the application is up ([start]). */
    @Volatile private var categories: AffCategories? = null

    override fun start(context: SourceContext) {
        categories = AffCategories(context.database)
    }

    /**
     * An author's page, the list of an archive's works, and a fandom's page: its category's in its archive, where a
     * page linked it ([AffCategories]), else its archive's — an archive is a fandom's ("hp", "naruto") or a few
     * fandoms', listed on it.
     */
    override fun valueUrl(facet: String, key: String, name: String) =
        when (facet) {
            AUTHOR -> "https://members.$DOMAIN/profile.php?id=$key"
            ARCHIVE -> AffCategories.archivePage(key)
            FANDOM -> AffCategories.fandomPage(key, categories)
            else -> null
        }

    /** An author of the site by their own page, "https://members.adult-fanfiction.org/profile.php?id=123". */
    override fun authorOf(url: String): String? = AUTHOR_PAGE.find(url)?.groupValues?.get(1)

    override fun siteIdOf(url: String): String? = workOf(url)

    override val pageDecor =
        PageDecor(
            panelAfter = HEADER,
            facets =
                listOf(
                    FacetDecor(Books.TAGS.key, after = HEADER),
                    FacetDecor(UniverseFacets.UNIVERSE, after = HEADER),
                    FacetDecor(UniverseFacets.CHARACTERS, after = HEADER),
                    FacetDecor(UniverseFacets.SECONDARY_CHARACTERS, after = HEADER),
                    FacetDecor(UniverseFacets.PAIRINGS, after = HEADER),
                ),
            // A work's card in every list — an archive's, a category's, a search — and on an author's page, of another
            // markup
            cards = CardDecor("${AffPages.CARD}, ${AffProfiles.CARD}", "a.story-title, ${AffProfiles.LINK}"),
            // "Next »" is the last link of the pagination; on the last page a number is
            nextPage = "div.pagination > a.pagination-btn:last-child",
        )

    override fun capture(page: CapturedPage, context: SourceContext): List<Long> = AffPages(context).read(page)

    override fun captureWithKeys(page: CapturedPage, context: SourceContext): ParsedPage {
        val links = mutableListOf<String>()
        return PageContents.capture(context, extra = links) { target ->
            AffPages(target) { doc ->
                    val categories = AffCategories.links(doc)
                    AffCategories(context.database).learn(categories)
                    links += AffCategories.keys(categories)
                }
                .read(page, keepForRetry = true)
        }
    }

    override fun pageKeys(page: CapturedPage): List<String> {
        val links = mutableListOf<String>()
        return PageContents.read(extra = links) { context ->
            AffPages(context) { doc -> links += AffCategories.keys(AffCategories.links(doc)) }.read(page)
        }
    }

    /** The site's habit: a pairing "A/B" of names; a name alone a character. */
    override val castHabit = CastHabit { entries -> SaidCast.of(entries.map { it.name ?: it.key }, '/') }

    /**
     * The work's chapters, every one, read as if the browser had asked for them: the first chapter's page names the
     * others. Of a work known by its card alone: one never known is not read — its card tells whether it is kept.
     */
    private fun refresh(itemId: Long, context: SourceContext): Boolean {
        val site = context.items.find(itemId)?.siteId
        val first = site?.let(::itemUrl)
        val read = first?.let { pacedSite.page(it, context.settings).found() }
        val captured = read != null && itemId in capture(CapturedPage(first, read, Instant.now()), context)
        if (captured) otherChapters(itemId, site!!, context)
        return captured
    }

    /**
     * The chapters of the work [itemId], the site naming it [site], but its first, each read as its own page, in order.
     */
    private fun otherChapters(itemId: Long, site: String, context: SourceContext) {
        context.items
            .parts(itemId)
            .keys
            .filter { it != FIRST_PART }
            .sortedBy { it.toIntOrNull() }
            .forEach { part ->
                val url = partUrl(site, part)
                pacedSite.page(url, context.settings).found()?.let {
                    capture(CapturedPage(url, it, Instant.now()), context)
                }
            }
    }

    companion object {
        /** A work's page, by the site's id of it: its archive and its number there. */
        fun workUrl(itemId: String): String {
            val (archive, number) = parts(itemId)
            return "https://$archive.$DOMAIN/story.php?no=$number"
        }

        /** The site's id of the work a page of it is ([workUrl], a chapter of it); null of another page. */
        fun workOf(url: String): String? =
            ITEM_ADDRESS.find(url)?.groupValues?.let { (_, archive, number) -> idOf(archive, number) }

        /** An author's own page: their key. */
        private val AUTHOR_PAGE =
            Regex("^https?://members\\.adult-fanfiction\\.org/profile\\.php\\?(?:[^#]*&)?id=(\\d+)")

        const val ID = "aff"
        const val DOMAIN = "adult-fanfiction.org"
        const val HOME = "https://www.$DOMAIN"

        /** A work's id: its archive and its number there, "hp-600100589". */
        fun idOf(archive: String, number: String) = "$archive-$number"

        /** The archive of a work's id: its subdomain. */
        fun archiveOf(itemId: String): String = parts(itemId).first

        /** The archive and the number of a work's id. */
        private fun parts(itemId: String): Pair<String, String> =
            itemId.substringBeforeLast('-') to itemId.substringAfterLast('-')

        /** A work's page and its reviews: "https://<archive>.adult-fanfiction.org/story.php?no=<number>&chapter=2". */
        private val ITEM_ADDRESS =
            Regex("^https?://([a-z0-9]+)\\.adult-fanfiction\\.org/(?:story|reviews)\\.php\\?(?:[^#]*&)?no=(\\d+)")

        /** The header of a work's page: its title, its author, its category and statistics. */
        private const val HEADER = "div.card:has(> div > div.story-header-two-column)"

        /** The chapter a work's page shows when it names none. */
        const val FIRST_PART = "1"

        /** Says what asks: one work's pages at its reader's request. */
        private const val USER_AGENT =
            "recommend4me-bot (a personal recommender; one work's pages at its user's request)"

        private val PAUSE: Duration = Duration.ofSeconds(3)

        const val AUTHOR = "author"
        const val ARCHIVE = "archive"
        const val FANDOM = "fandom"
        const val CATEGORY = "category"
        const val DIRECTION = "direction"
        const val STATUS = "status"
        const val RATING = "rating"
        const val TAG = "tag"
        const val PAIRING = "pairing"

        const val PARTS = "parts"
        const val VIEWS = "views"
        const val RECOMMENDED = "recommended"
        const val REVIEWS = "reviews"
        const val READING = "reading"

        const val ANNOTATION = "annotation"
        const val PAIRINGS_LINE = "pairingsLine"
    }
}
