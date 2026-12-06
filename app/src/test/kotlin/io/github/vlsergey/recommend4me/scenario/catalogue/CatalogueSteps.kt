package io.github.vlsergey.recommend4me.scenario.catalogue

import io.cucumber.java.en.Given
import io.github.vlsergey.recommend4me.api.model.FacetCorrection
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.scenario.site.SiteWorkSteps
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.suggestion.FacetSuggestions
import io.github.vlsergey.recommend4me.tag.TagRenaming
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.tag.TagVectors
import io.github.vlsergey.recommend4me.tag.Tags
import io.github.vlsergey.recommend4me.task.inBackground
import io.github.vlsergey.recommend4me.textvector.TextVectors
import io.github.vlsergey.recommend4me.textvector.encodeNow
import io.github.vlsergey.recommend4me.worklist.ListIndexing

/**
 * THE CATALOGUE OF SPACE AND DRAGONS of a site: [WORKS_OF_A_KIND] works of each of two kinds, [TOLD_OTHERWISE] more of
 * each told in other words, one more of the first kind the site gave a tag of the other by mistake, and one of the
 * first kind it gave nothing — the works told otherwise so many that the one tagged by mistake, the nearest to it by
 * its words, is not all it is judged by. The user's tags on every work of a kind but its first, all of them named: the
 * models learn of the user's word alone. Made, as after the quiet: the list's index, the texts' vectors, the tags
 * counted and encoded, the facets' models fitted.
 */
class CatalogueSteps(
    private val siteWorks: SiteWorkSteps,
    private val stores: Stores,
    private val captures: CaptureController,
    private val corrections: CorrectionsController,
    private val indexing: ListIndexing,
    private val textVectors: TextVectors,
    private val tags: Tags,
    private val renaming: TagRenaming,
    private val tagVectors: TagVectors,
    private val suggestions: FacetSuggestions,
) {
    /** A work of the site: "<work>|<title>|<tags>|<annotation>[|<pairings>]". */
    private fun capture(source: String, body: String) = siteWorks.sendInOrder(source, body.split('|'))

    private fun idOf(source: String, work: String): Long =
        stores.source(source)?.items?.idOf(work) ?: error("$source has no work $work")

    /** The key of the normalized tag the site's tag [name] is bound to. */
    private fun tagOf(source: String, name: String) =
        TagRepository.key(stores.typeOf(source).tags.bindingsOf(source, listOf(name)).getValue(name))

    @Given("the site {string} has the catalogue of space and dragons, the user's tags on its works")
    fun catalogue(source: String) {
        repeat(WORKS_OF_A_KIND) { k ->
            capture(
                source,
                "s$k|${title(2 * k)}|${tagsOf(k, "space", "ships")}" +
                    "|Starships cross the galaxy, pilots fight in orbit near distant planets $k" +
                    "|${pairingOf(k, "Pilot/Captain", "Knight/Princess")}",
            )
            capture(
                source,
                "d$k|${title(2 * k + 1)}|${tagsOf(k, "dragons", "magic")}" +
                    "|A dragon guards the castle, wizards cast spells and magic $k" +
                    "|${pairingOf(k, "Knight/Princess", "Pilot/Captain")}",
            )
        }
        repeat(TOLD_OTHERWISE) { k ->
            capture(source, "sp$k|Pilots $k|space|Pilots fly starships in orbit near planets $k|Pilot/Captain")
            capture(source, "dk$k|Knights $k|dragons|A knight guards the princess in the castle $k|Knight/Princess")
        }
        capture(
            source,
            "w1|Wrong tag|space,ships,magic" +
                "|Starships cross the galaxy, pilots fight in orbit near distant planets|Pilot/Captain",
        )
        capture(source, "x1|Lost fleet||Pilots of starships lost beyond the galaxy fight near planets|")
        (1 until WORKS_OF_A_KIND).forEach { k ->
            tagged(source, "s$k", if (k % THIRD == 0) listOf("space") else listOf("space", "ships"))
            tagged(source, "d$k", if (k % THIRD == 0) listOf("dragons") else listOf("dragons", "magic"))
        }
        val store = stores.source(source)!!
        inBackground {
            indexing.writeWaiting(store.type)
            textVectors.encodeNow(store.type)
            tags.scope()?.let { renaming.rename(it, it.facet) }
            tagVectors.fill()
        }
        inBackground { suggestions.refresh(store) }
    }

    /** The work said by the user to have the [names] of the site's tags and no other. */
    private fun tagged(source: String, work: String, names: List<String>) {
        val id = idOf(source, work)
        names.forEach {
            corrections.correctFacet(source, id, FacetCorrection(TAGS, added = true, key = tagOf(source, it)))
        }
        corrections.completeFacet(source, id, TAGS)
    }

    private companion object {
        const val TAGS = "tags"
        const val WORKS_OF_A_KIND = 20
        const val TOLD_OTHERWISE = 12

        /** Of every [UNTAGGED]th work no tag, of every [THIRD]th one tag of its two. */
        const val UNTAGGED = 5
        const val THIRD = 3

        /** Of every [UNPAIRED]th work no pairing; of those [CROSSED] of [CROSSINGS] the other kind's pairing too. */
        const val UNPAIRED = 4
        const val CROSSINGS = 7
        const val CROSSED = 3

        val NAMES =
            listOf(
                "Anna",
                "Boris",
                "Clara",
                "Denis",
                "Elena",
                "Fedor",
                "Galina",
                "Igor",
                "Kira",
                "Leonid",
                "Maria",
                "Nikita",
                "Olga",
                "Pavel",
            )
        val ENDINGS = listOf("Story", "Summer", "Letters", "Road", "Winter")

        /** Titles of all sorts, that tell nothing of the kind: the description does. */
        fun title(i: Int) =
            "${NAMES[i % NAMES.size]} and ${NAMES[(i * PARTNER_STEP + PARTNER_SHIFT) % NAMES.size]} " +
                ENDINGS[i % ENDINGS.size]

        /** The second name of a title, drawn apart from the first. */
        const val PARTNER_STEP = 5
        const val PARTNER_SHIFT = 3

        /** As on a site: some works with one tag of their two, some untagged. */
        fun tagsOf(k: Int, one: String, two: String) =
            when {
                k % UNTAGGED == 0 -> ""
                k % THIRD == 0 -> one
                else -> "$one,$two"
            }

        /** Some without pairings, and some crossovers: the other kind's pairing beside the own one. */
        fun pairingOf(k: Int, own: String, other: String) =
            when {
                k % UNPAIRED == 0 -> ""
                k % CROSSINGS == CROSSED -> "$own, $other"
                else -> own
            }
    }
}
