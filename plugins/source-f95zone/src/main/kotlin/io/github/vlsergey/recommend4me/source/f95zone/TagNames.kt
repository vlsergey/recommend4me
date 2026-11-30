package io.github.vlsergey.recommend4me.source.f95zone

import io.github.vlsergey.recommend4me.source.SourceContext

/**
 * The names of the tag and prefix ids the feed gives: from the site's dictionary, which only a logged-in session gets,
 * or else worked out from the thread pages.
 */
class TagNames(private val context: SourceContext) {

    private val threads = F95Threads(context.database)
    private val prefixes = F95Prefixes(context.database)
    private val tags = F95Tags(context.database)

    /** The site's dictionary: every name it gives replaces an inferred one. */
    fun replace(dictionary: SiteDictionary) {
        context.items.nameFacetValues(F95Zone.TAG, dictionary.tags.mapKeys { it.key.toString() })
        tags.forgetInferred(dictionary.tags.keys)
        dictionary.prefixes.forEach { prefixes.save(it.id, it.name, it.group) }
        dictionary.prefixes
            .groupBy { F95Games.facetOfGroup(it.group) }
            .forEach { (facet, list) ->
                context.items.nameFacetValues(facet, list.associate { it.id.toString() to it.name })
            }
    }

    /**
     * Names of tags nobody told us, worked out from the games: the feed gives tag ids, a thread page gives tag names,
     * and the name of an id is the one name every game with that id has. Each settled id takes its name out of the
     * running for the others, so it is repeated until nothing more settles. Inferred names are worked out again as a
     * whole every time, and the dictionary of the site, when a session gets it, overrides them.
     *
     * ONLY COMPLETE LISTS COUNT: a guest is not shown some tags, and a game whose page lists fewer names than the feed
     * gives ids would leave a wrong name as the only one in common.
     */
    fun infer() {
        // The games' tag ids: the tags the games have a page at a time, then the games of them by the index of the
        // values — not every game's values read
        val ids = HashMap<Long, List<Int>>()
        tagsOfGames().chunked(TAGS_AT_ONCE).forEach { chunk ->
            context.items.keysOfItemsWith(F95Zone.TAG, chunk).forEach { (id, keys) ->
                ids[id] = keys.mapNotNull { it.toIntOrNull() }
            }
        }
        val games = threads.tagLists().mapNotNull { (id, names) -> ids[id]?.let { it to names } }
        val withNames = games.filter { (tagIds, names) ->
            names.isNotEmpty() && tagIds.toSet().size == names.toSet().size
        }
        val inferredBefore = tags.inferred()
        // The names the dictionary gave: every named tag that is not an inferred one
        val allIds = withNames.flatMap { it.first }.toSet()
        val given = HashMap<Int, String>()
        val known = namesOf(allIds)
        known.filterKeys { it !in inferredBefore }.forEach { (id, name) -> given[id] = name }
        val unknown = allIds - given.keys
        val taken = given.values.toMutableSet()
        val found = HashMap<Int, String>()
        var settled = true
        while (settled) {
            settled = false
            for (id in unknown - found.keys) {
                val candidates =
                    withNames.filter { id in it.first }.map { it.second.toSet() }.reduce { a, b -> a intersect b } -
                        taken
                if (candidates.size == 1) {
                    found[id] = candidates.single()
                    taken += candidates.single()
                    settled = true
                }
            }
        }
        context.items.nameFacetValues(F95Zone.TAG, found.mapKeys { it.key.toString() })
        tags.replaceInferred(found.keys)
    }

    /** The names the facet values of tags have now. */
    private fun namesOf(ids: Set<Int>): Map<Int, String> = tags.names(ids)

    /** Every tag the games have, the tags of the most games first: a page of them at a time, chosen in the database. */
    private fun tagsOfGames(): List<String> {
        val out = ArrayList<String>()
        do {
            val page = context.items.valuesByUses(F95Zone.TAG, out.size, TAGS_AT_ONCE).map { it.first }
            out += page
        } while (page.size == TAGS_AT_ONCE)
        return out
    }

    private companion object {
        /** The tags read of the database at a time, and asked for the games of at once. */
        const val TAGS_AT_ONCE = 1000
    }
}
