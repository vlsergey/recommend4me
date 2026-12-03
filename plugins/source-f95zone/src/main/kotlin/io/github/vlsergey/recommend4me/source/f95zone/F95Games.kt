package io.github.vlsergey.recommend4me.source.f95zone

import io.github.vlsergey.recommend4me.contenttype.AgeRating
import io.github.vlsergey.recommend4me.contenttype.StandardLanguages
import io.github.vlsergey.recommend4me.source.FacetValue
import io.github.vlsergey.recommend4me.source.ItemHead
import io.github.vlsergey.recommend4me.source.SourceContext
import java.time.Instant

/**
 * Writes what f95zone says of its games into the application's items: the feed's entry of a game and its thread page.
 */
class F95Games(
    private val context: SourceContext,
    private val threads: F95Threads,
    /** Told as a thread page is written: its header counts the game's reviews ([ReviewReading]). */
    private val threadWritten: () -> Unit = {},
) {

    private val items = context.items
    private val knownPrefixes = F95Prefixes(context.database)

    /** Writes a feed entry; true when the game is new or its version changed. */
    fun fromFeed(item: FeedItem, now: Instant, groups: Map<Int, String?>): Boolean {
        val site = item.threadId.toString()
        val upserted =
            items.upsert(
                ItemHead(site, F95Client.threadUrl(item.threadId), item.title, item.version, item.updatedAt),
                now,
            )
        val id = upserted.id
        val changed = upserted.changed
        prefixes(id, item.prefixIds, groups)
        items.setFacet(id, F95Zone.TAG, item.tagIds.map { FacetValue(it.toString()) })
        // A game of the site is for adults: R to NC-21, which one the model works out of its tags (user, 2026-10-26)
        AgeRating.write(items, id, AgeRating.between(AgeRating.R, AgeRating.NC21))
        item.creator
            .trim()
            .takeIf { it.isNotEmpty() }
            ?.let { items.setFacet(id, F95Zone.DEVELOPER, listOf(FacetValue(it.lowercase(), it))) }
        items.setNumbers(
            id,
            mapOf(
                F95Zone.LIKES to item.likes.toDouble(),
                F95Zone.VIEWS to item.views.toDouble(),
                F95Zone.SITE_RATING to item.rating,
            ),
        )
        items.setPictures(id, listOf(item.coverUrl) + item.screenshotUrls)
        return changed
    }

    /** The prefixes of a game, each in the facet of its group: engine, status, other. */
    fun prefixes(id: Long, prefixIds: List<Int>, groups: Map<Int, String?>) {
        val byFacet = prefixIds.groupBy { facetOfGroup(groups[it]) }
        F95Zone.PREFIX_FACETS.forEach { facet ->
            items.setFacet(id, facet, byFacet[facet].orEmpty().map { FacetValue(it.toString()) })
        }
    }

    /**
     * Writes what a thread page says of the game; [fresh] a page just read, not a kept one read again. A page without
     * the thread's first post says nothing of it: nothing is written, the game is not marked read. Of the numbers only
     * those the header shows: one it does not show is not known to be gone.
     */
    fun fromThread(id: Long, page: ThreadPage, loggedIn: Boolean, now: Instant, fresh: Boolean) {
        if (!page.hasFirstPost) return
        page.prefixes.forEach { (prefix, name) -> knownPrefixes.save(prefix, name, null) }
        F95Zone.PREFIX_FACETS.forEach { facet ->
            items.nameFacetValues(facet, page.prefixes.associate { (p, n) -> p.toString() to n })
        }
        if (page.prefixes.isNotEmpty()) prefixes(id, page.prefixes.map { it.first }, knownPrefixes.groups())
        items.setTexts(
            id,
            mapOf(
                F95Zone.OVERVIEW to
                    listOfNotNull(page.overview, page.overviewSpoilers).joinToString("\n\n").ifBlank { null },
                F95Zone.GENRE to page.genre,
                F95Zone.NOTES to page.developerNotes,
                F95Zone.CHANGELOG_LATEST to page.changelogLatest,
                F95Zone.CHANGELOG to page.changelog,
                F95Zone.ATTRIBUTES to
                    page.attributes.entries.joinToString("\n") { (k, v) -> "$k: $v" }.ifBlank { null },
            ),
        )
        attributeFacets(page.attributes).forEach { (facet, values) -> items.setFacet(id, facet, values) }
        items.setNumbers(
            id,
            listOfNotNull(
                    page.ratingAverage?.let { F95Zone.THREAD_RATING to it },
                    page.ratingCount?.let { F95Zone.VOTES to it.toDouble() },
                    page.reviewCount?.let { F95Zone.REVIEWS to it.toDouble() },
                )
                .toMap(),
        )
        val version = items.find(id)?.version ?: return
        if (fresh) threads.saveDetails(id, version, loggedIn, now, page.headerOutdated, page.tags, page.reviewCount)
        else threads.saveParsed(id, page.headerOutdated, page.tags, page.reviewCount)
        threadWritten()
    }

    companion object {
        /** The labels of the first post's "Label: value" lines that are facets, by their facet. */
        private val ATTRIBUTE_FACETS =
            mapOf(
                "censored" to F95Zone.CENSORED,
                "censorship" to F95Zone.CENSORED,
                "os" to F95Zone.OS,
                "platform" to F95Zone.OS,
                "platforms" to F95Zone.OS,
                "language" to F95Zone.LANGUAGE,
                "languages" to F95Zone.LANGUAGE,
                "voiced" to F95Zone.VOICED,
            )

        /** The longest piece of an attribute taken for a value: a longer one is a sentence, not a name. */
        private const val MAX_ATTRIBUTE_VALUE = 30

        /**
         * The values of the facets the attributes give: "Windows, Linux" is two; a language by its code ("English" —
         * "en"), when one of a known name.
         */
        fun attributeFacets(attributes: Map<String, String>): Map<String, List<FacetValue>> {
            val out = F95Zone.ATTRIBUTE_FACETS.associateWith { ArrayList<FacetValue>() }
            attributes.forEach { (label, value) ->
                val facet = ATTRIBUTE_FACETS[label.lowercase()] ?: return@forEach
                value
                    .split(',', '/', ';', '|')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() && it.length <= MAX_ATTRIBUTE_VALUE }
                    .forEach { name ->
                        val key =
                            (if (facet == F95Zone.LANGUAGE) StandardLanguages.codeOf(name) else null)
                                ?: name.lowercase()
                        out.getValue(facet) += FacetValue(key, name)
                    }
            }
            return out
        }

        fun facetOfGroup(group: String?): String =
            when (group?.lowercase()) {
                "engine" -> F95Zone.ENGINE
                "status" -> F95Zone.STATUS
                else -> F95Zone.OTHER
            }
    }
}
