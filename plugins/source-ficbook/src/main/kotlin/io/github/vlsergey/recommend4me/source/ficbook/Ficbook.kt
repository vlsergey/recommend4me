package io.github.vlsergey.recommend4me.source.ficbook

import io.github.vlsergey.recommend4me.contenttype.AgeRating
import io.github.vlsergey.recommend4me.contenttype.Books
import io.github.vlsergey.recommend4me.contenttype.StandardNumbers
import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.CardDecor
import io.github.vlsergey.recommend4me.source.CatalogueJobs
import io.github.vlsergey.recommend4me.source.FacetDecor
import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.FacetRole
import io.github.vlsergey.recommend4me.source.NumberDef
import io.github.vlsergey.recommend4me.source.NumberScale
import io.github.vlsergey.recommend4me.source.PageDecor
import io.github.vlsergey.recommend4me.source.PageDownload
import io.github.vlsergey.recommend4me.source.PictureDecor
import io.github.vlsergey.recommend4me.source.ReviewDecor
import io.github.vlsergey.recommend4me.source.SignalDef
import io.github.vlsergey.recommend4me.source.Source
import io.github.vlsergey.recommend4me.source.SourceContext
import io.github.vlsergey.recommend4me.source.SourceSchema
import io.github.vlsergey.recommend4me.source.TextDef
import io.github.vlsergey.recommend4me.source.TextRole
import io.github.vlsergey.recommend4me.source.WantedPage
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * ficbook.net — fanfics and originals, read in the browser and seen by the extension only: the site checks its
 * visitors, and the application requests no page of it. What a page shows is kept: the cards of every list, a work's
 * header with its table of contents, the text of every part read, and the readers' comments ("Отзывы") as the opinions
 * of other people about the work. What a tag means the browser asks the site's search of tags for, from a page of the
 * site open in it ([describing]).
 *
 * AUTHORS AND FANDOMS KNOWN BY THEIR NAMES ALONE: of the works a one-time import of a dump of the site wrote
 * (2026-11-17), an author or a fandom the dump gave by its name, the site's own key unknown, is keyed by the name under
 * [NAME_KEY] — no page of the site has it. A tag is the site's id of its page, its name and description bound to it
 * (user, 2026-11-18); the dump's tags were given their ids by the kept pages once (V4), a name of no tag found keyed by
 * the name as well. A page of the site that gives an author of such a name a key gives it every work of the name
 * ([FacetDef.byName]): an account's name is one account, a fandom's or a tag's name may be several.
 */
class Ficbook : Source {
    override val id = ID
    override val contentType = "books"
    override val homepage = BASE
    override val pageDownload: PageDownload? = null

    override val catalogueJobs: CatalogueJobs? = null

    override val schema =
        SourceSchema(
            facets =
                listOf(
                    Books.AUTHOR.asFacet(AUTHOR, byName = NAME_KEY),
                    FacetDef(COAUTHOR, partOf = AUTHOR),
                    FacetDef(BETA, people = true),
                    FacetDef(GAMMA, people = true),
                    Books.FANDOM.asFacet(FANDOM, byName = NAME_KEY),
                    // One direction, one age rating and one status a work: columns of the item's row (SingleFacets)
                    Books.DIRECTION.asFacet(DIRECTION, single = true),
                    AgeRating.SITE.asFacet(single = true),
                    Books.STATUS.asFacet(STATUS),
                    Books.TAG.asFacet(TAG, byName = NAME_KEY),
                    // The pairings and characters as the authors write them: the site's strings, kept as they
                    // are; the application works the characters and pairings of the universes out of them
                    Books.PAIRINGS.asFacet(PAIRING),
                    FacetDef(SERIES, searchWeight = 0.7f, role = FacetRole.SERIES),
                ),
            numbers =
                listOf(
                    StandardNumbers.WORDS.asNumber(WORDS),
                    NumberDef(PAGES, NumberScale.LOG),
                    Books.PARTS.asNumber(PARTS),
                    StandardNumbers.LIKES.asNumber(LIKES),
                    NumberDef(COMMENTS, NumberScale.LOG),
                    StandardNumbers.COMMENTS_CLOSED.asNumber(COMMENTS_CLOSED),
                ),
            texts =
                listOf(
                    TextDef(ANNOTATION, block = "text:annotation", searchWeight = 0.6f, role = TextRole.DESCRIPTION),
                    TextDef(NOTES, block = "text:notes", searchWeight = 0.5f, role = TextRole.NOTES),
                    TextDef(DEDICATION, searchWeight = 0.3f, role = TextRole.NOTES),
                    TextDef(PAIRINGS_LINE, searchWeight = 0.7f),
                ),
            reviews = true,
            parts = true,
            universeLine = PAIRINGS_LINE,
            // A work of the fandom "Ориджиналы" is an original one
            kindFrom = FANDOM,
        )

    /** Its own changes of the values kept: the direction made a standard one. */
    override val migrations = listOf("classpath:db/ficbook")

    override val capturePatterns =
        listOf(
            Regex(
                "https://ficbook\\.net/" +
                    "(readfic|fanfiction|tags|authors|collections|series|pairings|find|find-fanfics[^/?#]*" +
                    "|popular-fanfics[^/?#]*|recommendation|home/[^?#]*)([/?#].*)?"
            )
        )

    /**
     * 2: the line of pairings and characters kept as the site writes it; a pairing is one whatever the order of its
     * names. 3: whether a work is fan fiction, by its fandom. 4: the promotion of another work the site puts among the
     * paragraphs of a part is not its text. 5: the standard statuses; the user's marks of a work — liked, read,
     * followed. 6: the pairings and the characters alone in one field, every entry of the line as written; the fandom a
     * standard one. 7: what a tag's own page says the tag means. 8: the direction a standard one, with AO3's category.
     * 9: the covers as the site draws them now: of a work's own page, and of a card of a list as a picture. 10: the
     * covers of the cards of a list, a picture of a source for every width. 11: a tag's synonyms, of its own page and
     * of the search of tags — each a tag of its own of the same thing. 12: the series' own pages and an author's list
     * of them. 13: what a fandom's own page says it is of. 14: the co-authors of a work's header, authors of it as its
     * author is. 15: its betas and gammas, facets of their own. 16: the betas and the gammas written anew, people of
     * the site bound as they are written (V3). 17: a tag by its id, its name and description bound to it (V4). 18: a
     * synonym of a tag by its name, its id counting the synonyms, not the tags (V5). 19: the translators of a
     * translation its authors, as the site marks them. 20: the co-authors a facet of their own, a part of the authors:
     * a list's card writes the author alone, the work's header the co-authors; a profile's list of the works an author
     * co-wrote or beta-read adds them. 21: the menu of an author's profile, how many works the site gives the author of
     * every role. 22: a profile's list of the works an author gamma-read adds them to the gammas. 23: whether the
     * author closed the comments of the work, of its header.
     */
    override val parserVersion = 23

    override val signals =
        listOf(
            Books.READ.asSignal(),
            Books.LIKED.asSignal(),
            SignalDef(SIGNAL_FOLLOWED, setOf(Books.YES.key)),
        )

    override fun itemUrl(itemId: String) = "$BASE/readfic/$itemId"

    /** A part's own page, by the id of its address; the text of a work of one part is on the work's page. */
    override fun partUrl(itemId: String, partId: String) =
        if (partId == ONLY_PART) itemUrl(itemId) else "$BASE/readfic/$itemId/$partId"

    /**
     * A value's own page — an author's, a tag's — by the id of its address; none of a value known by its name alone
     * ([NAME_KEY]).
     */
    override fun valueUrl(facet: String, key: String, name: String) =
        if (key.startsWith(NAME_KEY)) null
        else
            when (facet) {
                AUTHOR,
                COAUTHOR,
                BETA,
                GAMMA -> "$BASE/authors/$key"
                SERIES -> "$BASE/series/$key"
                // "books/rouling_dzhoan___garri_potter": the fandom's page of its works
                FANDOM -> "$BASE/fanfiction/$key"
                TAG -> "$BASE/tags/$key"
                else -> null
            }

    /**
     * An author of the site by their own page, "https://ficbook.net/authors/2492122". An address of the site's older
     * kind names the account — "https://ficbook.net/authors/Мышилла", as the places of the authors on other sites still
     * give them — and is the author known by the name, as the dump gave them: "name:Мышилла" ([NAME_KEY]).
     */
    override fun authorOf(url: String): String? =
        AUTHOR_PAGE.find(url)?.groupValues?.get(1)?.let { key ->
            if (AUTHOR_ID.matches(key)) key
            else NAME_KEY + runCatching { URLDecoder.decode(key.replace("+", "%2B"), Charsets.UTF_8) }.getOrDefault(key)
        }

    override fun siteIdOf(url: String): String? = ITEM_ADDRESS.find(url)?.groupValues?.get(1)

    override val pageDecor =
        PageDecor(
            panelAfter = "section.fanfic-hat",
            facets =
                listOf(
                    // The site's tags are its word, never answered on: the work's tags after them
                    FacetDecor(Books.TAGS.key, after = "section.fanfic-hat .tags"),
                    // The universes, characters and pairings worked out go in lines of their own under the site's block
                    // of them
                    FacetDecor(UniverseFacets.UNIVERSE, after = PAIRINGS_BLOCK),
                    FacetDecor(UniverseFacets.CHARACTERS, after = PAIRINGS_BLOCK),
                    FacetDecor(UniverseFacets.SECONDARY_CHARACTERS, after = PAIRINGS_BLOCK),
                    FacetDecor(UniverseFacets.PAIRINGS, after = PAIRINGS_BLOCK),
                ),
            reviews = ReviewDecor("article.comment-container[id^='com']", idPrefix = "com"),
            // The cover of the work's header; the covers of the cards are of other works
            pictures = PictureDecor("section.fanfic-hat .fanfic-hat-cover img"),
            cards = CardDecor("article.fanfic-inline", ".fanfic-inline-title a[href^='/readfic/']"),
            // The arrow to the right of the pages of a list; on its last page a span, not a link
            nextPage = "nav.pagination a.arrow:has(svg.arrow-right)",
            // The counts of the menu of an author's profile: the works of a role the source keeps fewer or more
            authorCounts = FicbookProfileMenu.DECOR,
        )

    override fun capture(page: CapturedPage, context: SourceContext): List<Long> = FicbookPages(context).read(page)

    /**
     * A tag by its own page, which says what it means; one known by its name alone ([NAME_KEY]) by the site's search of
     * tags, the one its page of all the tags asks — by the name, answering the tag's id, its description and its
     * synonyms, read by [FicbookPages]: the address carries the name, the answer known by it. A fandom by its own page,
     * whose heading says what it is of.
     */
    override fun describing(facet: String, tags: List<String>): List<WantedPage> =
        when (facet) {
            TAG ->
                tags.map { key ->
                    val name = key.removePrefix(NAME_KEY)
                    if (name != key) WantedPage(tagSearch(name), mapOf("title" to name))
                    else WantedPage("$BASE/tags/$key")
                }
            // A fandom known by its name alone has no page known
            FANDOM -> tags.filterNot { it.startsWith(NAME_KEY) }.map { WantedPage("$BASE/fanfiction/$it") }
            else -> emptyList()
        }

    companion object {
        /**
         * The key of an author, a fandom or a tag known by the name alone, the site's own unknown: "name:" before the
         * name. No page of the site has it: no address is made of it ([valueUrl]).
         */
        const val NAME_KEY = "name:"

        /** An author's own page: their key. */
        private val AUTHOR_PAGE = Regex("^https?://(?:www\\.)?ficbook\\.net/authors/([^/?#]+)")

        /** The site's own key of an author: a number, or of the newer accounts a UUID. */
        private val AUTHOR_ID = Regex("\\d+|[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")

        const val ID = "ficbook"
        const val BASE = "https://ficbook.net"

        /** A work's page, a part of it, its comments. */
        private val ITEM_ADDRESS = Regex("^https?://(?:www\\.)?ficbook\\.net/readfic/([0-9a-f-]+)(?:[/?#]|$)")

        /** The site's search of tags by a tag's name, posted with the name as "title": the name in the address too. */
        fun tagSearch(name: String) = "$BASE/tags/search?title=${URLEncoder.encode(name, Charsets.UTF_8)}"

        const val AUTHOR = "author"

        /**
         * The co-authors of a work — of a translation its co-translators —, a part of its authors ([FacetDef.partOf]):
         * a list's card shows the author alone, the work's header and a profile's list of the works co-written the
         * co-authors.
         */
        const val COAUTHOR = "coauthor"

        /**
         * The betas of a work and its gammas: who read it before its readers, marked so in its header; no authors of
         * it.
         */
        const val BETA = "beta"
        const val GAMMA = "gamma"
        const val FANDOM = "fandom"
        const val DIRECTION = "direction"
        const val STATUS = "status"
        const val SIGNAL_FOLLOWED = "followed"
        const val TAG = "tag"
        const val PAIRING = "pairing"
        const val SERIES = "series"

        const val WORDS = "words"
        const val PAGES = "pages"
        const val PARTS = "parts"
        const val LIKES = "likes"
        const val COMMENTS = "comments"
        const val COMMENTS_CLOSED = "commentsClosed"

        const val ANNOTATION = "annotation"
        const val NOTES = "notes"
        const val DEDICATION = "dedication"
        const val PAIRINGS_LINE = "pairingsLine"

        /** The block of a work's header with its pairings and characters. */
        private const val PAIRINGS_BLOCK = "section.fanfic-hat .description > .mb-10:has(a.pairing-link)"

        /** The part of a work of one part, whose text is on the work's own page. */
        const val ONLY_PART = "text"
    }
}
