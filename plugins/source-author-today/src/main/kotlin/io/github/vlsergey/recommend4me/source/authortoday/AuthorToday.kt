package io.github.vlsergey.recommend4me.source.authortoday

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

/**
 * author.today — books, read in the browser and seen by the extension only: the application requests no page of the
 * site. What a page shows is kept: the cards of every list, a work's page with its table of contents, its reviews, the
 * text of every chapter read; and the user's own marks on the work — the shelf of the library, the like, the reactions,
 * "not interested".
 */
class AuthorToday : Source {
    override val id = ID
    override val contentType = "books"
    override val homepage = BASE
    override val pageDownload: PageDownload? = null

    override val catalogueJobs: CatalogueJobs? = null

    override val schema =
        SourceSchema(
            facets =
                listOf(
                    Books.AUTHOR.asFacet(AUTHOR),
                    FacetDef(FORM, role = FacetRole.FORM),
                    Books.TAG.asFacet(TAG),
                    Books.STATUS.asFacet(STATUS),
                    FacetDef(SERIES, searchWeight = 0.7f, role = FacetRole.SERIES),
                    // The site's own word of a work's age: its "18+" or none, a flag (owner, 2026-12-06)
                    FacetDef(ADULT, feature = false, single = true),
                    // The age ratings the flag lets the work have; which one, the model works out of the tags
                    AgeRating.SITE.asFacet(
                        told =
                            AgeRating.toldBy(
                                ADULT,
                                mapOf(
                                    Books.YES.key to AgeRating.between(AgeRating.NC17, AgeRating.NC21),
                                    Books.NO.key to AgeRating.between(AgeRating.G, AgeRating.R),
                                ),
                            )
                    ),
                    Books.PAID.asFacet(PAID),
                    Books.BOUGHT.asFacet(BOUGHT),
                ),
            numbers =
                listOf(
                    // Characters, not words: a number of its own
                    StandardNumbers.CHARS.asNumber(CHARS),
                    StandardNumbers.VIEWS.asNumber(VIEWS),
                    StandardNumbers.LIKES.asNumber(LIKES),
                    NumberDef(COMMENTS, NumberScale.LOG),
                    NumberDef(REVIEWS, NumberScale.LOG),
                    NumberDef(AWARDS, NumberScale.LOG),
                    StandardNumbers.COMMENTS_CLOSED.asNumber(COMMENTS_CLOSED),
                ),
            texts =
                listOf(
                    TextDef(ANNOTATION, block = "text:annotation", searchWeight = 0.6f, role = TextRole.DESCRIPTION),
                    TextDef(NOTES, block = "text:notes", searchWeight = 0.5f, role = TextRole.NOTES),
                ),
            reviews = true,
            parts = true,
            // The site's genres, "Фанфик" among them, are among its tags
            kindFrom = TAG,
        )

    override val capturePatterns =
        listOf(
            Regex(
                "https://author\\.today/" +
                    "(work|reader|review|search|collection|collections|top|u/[^/]+/(works|library|reviews|series))([/?#].*)?"
            )
        )

    /** The block of a work's comments, loaded after the page: whether they are closed is read of it. */
    override val lateBlocks = listOf("#commentsAsync")

    /**
     * 2: whether a work is fan fiction, by its genres. 3: the standard statuses; the shelf of the finished as the
     * standard "read". 4: the shelf as the standard one. 5: the pages that failed when several pages of one work were
     * read at once read again. 6: the alternative history as a kind of its own, the erotic fan fiction as fan fiction.
     * 7: the age ratings a card lets the work have, by its "18+". 8: of a work without it, G to R. 9: the genres the
     * site's tags. 10: the series' own pages and an author's list of them, the number of a work in its series. 11:
     * whether a work's comments are closed to the public, by its block of comments. 12: whether the work's full text is
     * paid for, by its card and its page, and whether the user bought it, by the page of the user logged in; the user
     * logged in told by the header's link to their own page, the scripts never coming: the user's marks read again. 13:
     * the count of an author's works of the menu of their page. 14: the "18+" a flag of its own, and a work told free
     * or not bought by its card or page told so, not left without a word.
     */
    override val parserVersion = 14

    /** The genres kept before as a facet of their own moved among the site's tags. */
    override val migrations = listOf("classpath:db/author.today")

    override fun itemUrl(itemId: String) = "$BASE/work/$itemId"

    /** A chapter in the reader, by the id of its address. */
    override fun partUrl(itemId: String, partId: String) = "$BASE/reader/$itemId/$partId"

    /** An author's own page, by their login. */
    /** An author's page, and a series' page. */
    override fun valueUrl(facet: String, key: String, name: String) =
        when (facet) {
            AUTHOR -> "$BASE/u/$key"
            SERIES -> "$BASE/work/series/$key"
            else -> null
        }

    /** An author of the site by their own page, "https://author.today/u/login". */
    override fun authorOf(url: String): String? = AUTHOR_PAGE.find(url)?.groupValues?.get(1)

    override fun siteIdOf(url: String): String? = ITEM_ADDRESS.find(url)?.groupValues?.get(1)

    override val signals =
        listOf(
            Books.SHELF.asSignal(),
            Books.READ.asSignal(),
            Books.LIKED.asSignal(),
            SignalDef(
                SIGNAL_REACTION,
                setOf(
                    "Perfect",
                    "Waiting",
                    "ImpossibleToPutDown",
                    "Boring",
                    "Funny",
                    "Sadly",
                    "Cute",
                    "Wisely",
                    "Facepalm",
                    "DoNotRecommend",
                    "Obscene",
                    "Unclear",
                ),
            ),
            SignalDef(SIGNAL_HIDDEN, setOf(Books.YES.key)),
        )

    override val pageDecor =
        PageDecor(
            // After the whole card of the book: within it the columns are laid out by hand
            panelAfter = ".book-panel",
            // The site's tags, its genres among them, are its word, never answered on: the work's tags after them
            facets = listOf(FacetDecor(Books.TAGS.key, after = ".book-meta-panel .tags")),
            reviews = ReviewDecor("article.post[id^='post_']", idPrefix = "post_"),
            pictures = PictureDecor(".book-cover img.cover-image"),
            cards = CardDecor(".book-row", ".book-title a[href^='/work/']"),
            // "вперед →" of the pages of a list, over it and under it; on its last page a link of no address
            nextPage = "ul.pagination li.next a[rel=next][href]",
            // The count of the works of the menu of an author's page: the source keeps fewer or more
            authorCounts = AuthorTodayProfileMenu.DECOR,
        )

    override fun capture(page: CapturedPage, context: SourceContext): List<Long> = AuthorTodayPages(context).read(page)

    companion object {
        /** An author's own page: their key. */
        private val AUTHOR_PAGE = Regex("^https?://(?:www\\.)?author\\.today/u/([^/?#]+)")

        const val ID = "author.today"
        const val BASE = "https://author.today"

        /** A work's page, its reviews, a chapter in the reader. */
        private val ITEM_ADDRESS = Regex("^https?://(?:www\\.)?author\\.today/(?:work|reader)/(\\d+)(?:[/?#]|$)")

        const val AUTHOR = "author"
        const val FORM = "form"
        const val TAG = "tag"
        const val STATUS = "status"
        const val SERIES = "series"
        const val PAID = "paid"
        const val BOUGHT = "bought"

        /** The site's "18+" of a work: a flag, "yes" or "no" ([Books.YES], [Books.NO]). */
        const val ADULT = "adult"

        const val CHARS = "chars"
        const val VIEWS = "views"
        const val LIKES = "likes"
        const val COMMENTS = "comments"
        const val REVIEWS = "reviews"
        const val AWARDS = "awards"
        const val COMMENTS_CLOSED = "commentsClosed"

        const val ANNOTATION = "annotation"
        const val NOTES = "notes"

        /** The user's own: the shelf of the library the work is on. */
        const val SIGNAL_REACTION = "reaction"
        const val SIGNAL_HIDDEN = "hidden"
    }
}
