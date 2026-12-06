package io.github.vlsergey.recommend4me.contenttype

import io.github.vlsergey.recommend4me.source.FacetRole
import io.github.vlsergey.recommend4me.source.NumberScale
import io.github.vlsergey.recommend4me.source.ValueJoin
import io.github.vlsergey.recommend4me.universe.UniverseFacets

/**
 * BOOKS — novels, fan fiction, serials of any site — and their standard facets: what every source of books maps its own
 * facets onto. What the work is about is the text of the role
 * [DESCRIPTION][io.github.vlsergey.recommend4me.source.TextRole.DESCRIPTION] of every source.
 */
object Books {
    const val ID = "books"

    val AUTHOR = StandardFacet("author", role = FacetRole.AUTHOR, onCard = true, names = true, searchWeight = 1.0f)

    /**
     * Whether the whole of the work is written: of a site that tells only that, finished or in progress. Of a work
     * several sites have, the page of a site that has it finished is the one it is shown with (user, 2026-11-12); the
     * model reads the greatest status any of them tells, finished before in progress before frozen (user, 2026-11-16).
     */
    object Status {
        val FINISHED = StandardValue("finished", "Завершено", shownFirst = true)
        val IN_PROGRESS = StandardValue("in-progress", "В процессе")
        val FROZEN = StandardValue("frozen", "Заморожено")
    }

    val STATUS =
        StandardFacet(
            "status",
            values = listOf(Status.FINISHED, Status.IN_PROGRESS, Status.FROZEN),
            role = FacetRole.STATUS,
            filter = true,
            onCard = true,
            // A work is finished, in progress or frozen: one of them, as a site says it
            single = true,
            join = ValueJoin.FIRST_LISTED,
        )

    /**
     * Whom the work's relationships are between — AO3's category, ficbook's direction: of a site that says the work has
     * none ("No category", "Не определено"), no value.
     */
    object Direction {
        val GEN = StandardValue("gen", "Джен")
        val HET = StandardValue("het", "Гет")
        val SLASH = StandardValue("slash", "Слэш")
        val FEMSLASH = StandardValue("femslash", "Фемслэш")
        val MIXED = StandardValue("mixed", "Смешанная")
        val OTHER = StandardValue("other", "Другие виды отношений")
        val ARTICLE = StandardValue("article", "Статья")
    }

    val DIRECTION =
        StandardFacet(
            "direction",
            values =
                listOf(
                    Direction.GEN,
                    Direction.HET,
                    Direction.SLASH,
                    Direction.FEMSLASH,
                    Direction.MIXED,
                    Direction.OTHER,
                    Direction.ARTICLE,
                ),
            role = FacetRole.CONTENT,
            filter = true,
            onCard = true,
        )

    /** The tags as the site writes them ([StandardTags.TAG]). */
    val TAG = StandardTags.TAG

    /** The fandoms as the site writes them: the site's word of what the universes of the work are. */
    val FANDOM = UniverseFacets.FANDOM_FACET

    /** The pairings and characters as the site writes them, one field ([UniverseFacets.PAIRINGS_FACET]). */
    val PAIRINGS = UniverseFacets.PAIRINGS_FACET

    /** The work's tags, the normalized ones ([StandardTags.TAGS]). */
    val TAGS = StandardTags.TAGS

    /** How many chapters — parts — the work's text is in, whatever the site calls them: one filter of every site. */
    val PARTS = StandardNumber("parts", NumberScale.LOG, sortable = true, filterable = true)

    /** The value of a signal that is either set or not; of a flag of the site, set. */
    val YES = StandardValue("yes", "да")

    /** Of a flag of the site, not set: the site says so ([YES] its other value; of none, the site said nothing). */
    val NO = StandardValue("no", "нет")

    /** The user marked the work read on the site: on its shelf of the finished, with its box "read" ticked. */
    val READ = StandardSignal("read", listOf(YES))

    /** The user liked the work on the site. */
    val LIKED = StandardSignal("liked", listOf(YES))

    /**
     * THE FULL TEXT OF THE WORK IS PAID FOR (owner, 2026-12-05): a flag of the site — [YES] of a work whose whole text
     * the site gives only to those who paid, a work sold or by subscription; [NO] of a work the site gives free; none
     * of one the site has said nothing of (owner, 2026-12-06: a flag kept as one, in the form closest to the site). A
     * fact of the work: the model of the grades and of interest read it, the list is filtered by it.
     */
    val PAID = StandardFacet("paid", values = listOf(YES, NO), filter = true, single = true, none = true)

    /**
     * THE USER PAID FOR THE WORK'S TEXT (owner, 2026-12-05): a flag of the site — [YES] of a work [PAID] the user
     * bought on the site, [NO] of one the site says the user has not, none of one it has said nothing of. What the user
     * did, not what the work is: the list is filtered by it, no model reads it.
     */
    val BOUGHT =
        StandardFacet("bought", values = listOf(YES, NO), filter = true, single = true, feature = false, none = true)

    /** The shelves of a user's library on a site. */
    object Shelf {
        val READING = StandardValue("reading", "читаю")
        val SAVED = StandardValue("saved", "отложено")
        val FINISHED = StandardValue("finished", "прочитано")
        val DISLIKED = StandardValue("disliked", "не понравилось")
        val PURCHASED = StandardValue("purchased", "куплено")
    }

    /** The shelf of the user's library on the site the work is on; the shelf of the finished also sets [READ]. */
    val SHELF =
        StandardSignal("shelf", listOf(Shelf.READING, Shelf.SAVED, Shelf.FINISHED, Shelf.DISLIKED, Shelf.PURCHASED))

    val TYPE =
        ContentType(
            id = ID,
            universes = true,
            facets =
                listOf(
                    AUTHOR,
                    STATUS,
                    DIRECTION,
                    UniverseFacets.KIND_FACET,
                    TAG,
                    FANDOM,
                    PAIRINGS,
                    StandardLanguages.LANGUAGE,
                    AgeRating.SITE,
                    PAID,
                    BOUGHT,
                ),
            layer = listOf(TAGS, StandardLanguages.languages(single = true), AgeRating.RATING),
            signals = listOf(READ, LIKED, SHELF),
            numbers =
                listOf(
                    PARTS,
                    StandardNumbers.WORDS,
                    StandardNumbers.CHARS,
                    StandardNumbers.LIKES,
                    StandardNumbers.VIEWS,
                ),
        )
}
