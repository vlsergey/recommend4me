package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.api.model.ItemFacet
import io.github.vlsergey.recommend4me.api.model.SiteSaid
import io.github.vlsergey.recommend4me.correction.CharacterMark
import io.github.vlsergey.recommend4me.correction.FacetCorrection
import io.github.vlsergey.recommend4me.laps.Laps
import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.suggestion.Chance
import io.github.vlsergey.recommend4me.suggestion.FacetSuggestions
import io.github.vlsergey.recommend4me.value.ValueKey
import io.github.vlsergey.recommend4me.work.WorkClusters
import org.springframework.stereotype.Component

/**
 * Of items of works shown, every one's own values on its site and its chances of the facets wanted, read once a source
 * — one chain of the models a source for them all, not one an item ([WorkValueReader.membersRead]); or, of a card, of
 * the facets the model works out the values the list keeps them given beside the site's ([given]), no chance made.
 */
class MembersRead(
    val facets: Map<ItemKey, Map<String, List<String>>>,
    val chances: Map<ItemKey, Map<String, Map<ValueKey, Chance>>>,
    val given: Map<ItemKey, Map<String, List<ValueKey>>>? = null,
)

/**
 * WHAT THE SITES AND THE MODEL GIVE A WORK, of every item of it: its items' own values and chances read once a source
 * ([membersRead]), joined into the work's ([ofWork]) and shown as the interface shows a work's facets ([facets]) — of a
 * card of the list ([ItemCards]), of the screen of a work and of the site's page alike.
 */
@Component
class WorkValueReader(private val suggestions: FacetSuggestions) {
    /**
     * The facets of an item for the interface: every value with its name, the user's word on it, the model's chance of
     * it, and whether the model gave it; [sources] what every site of the work says of a field, for a form to show
     * above it ([ShownFacets]).
     */
    fun facets(
        store: SourceStore,
        work: WorkValues,
        corrections: List<FacetCorrection>,
        names: Map<String, Map<ValueKey, String>>,
        sources: Map<String, List<SiteSaid>> = emptyMap(),
        /** The facets shown with no value too: a value can be added to them. */
        empty: (FacetDef) -> Boolean = { false },
        /** The facets whose values are said all named, none offered besides, with who said it: null the owner. */
        complete: Map<String, String?> = emptyMap(),
        /**
         * Of values read already, what the catalogue says of them, null of one it says nothing of: facet to key to it.
         */
        described: Map<String, Map<ValueKey, String?>> = emptyMap(),
        /** The marks of the work's characters ([CharacterMark]): none read of a card. */
        marks: List<CharacterMark> = emptyList(),
        only: (String) -> Boolean,
    ): List<ItemFacet> {
        val ofTags = store.schema.facets.any { only(it.key) && it.key in store.tagFacets }
        val shown = ShownFacets(store, work, corrections, names, sources, empty, complete, ofTags, described, marks)
        return store.schema.facets.filter { only(it.key) }.mapNotNull(shown::of)
    }

    /**
     * What the sites and the model give the work of the item [key] in the facets the application works out — the
     * universes, the characters, the pairings, the tags, the age rating: of every item of a work of several, over its
     * own [site] values and [chances]; a value given by more than one, by the likeliest. The rest of the facets are the
     * site's own word on the item. The same whichever item of the work is read: the form of a work does not change with
     * the site.
     */
    fun ofWork(
        type: TypeStore,
        clusters: WorkClusters,
        key: ItemKey,
        site: Map<String, List<String>>,
        chances: Map<String, Map<ValueKey, Chance>>?,
        wanted: Collection<String>? = null,
        /** The work's other items read already, with those of other works: read here when not. */
        read: MembersRead? = null,
    ): WorkValues {
        val members = clusters.members(key)
        val store = type.source(key.source)!!
        val layer = store.schema.facets.filter { it.editable && (wanted == null || it.key in wanted) }
        val sites = SitesGive()
        // What each item gives is told by its own source: its tags are bound there
        members
            .groupBy { it.source }
            .forEach { (source, items) ->
                type.source(source)?.let { s -> sites.read(s, source, items, key, site, layer) }
            }
        val own =
            WorkValues(
                store.kinds.keysOf(site),
                chances,
                sites.bySite,
                sites.lets,
                read?.given?.let { it[key].orEmpty() },
            )
        val others = members.drop(1)
        return if (others.isEmpty()) own
        else withOthers(store, others, own, wanted, read ?: membersRead(type, others, wanted))
    }

    /**
     * THE ITEMS OF A WORK READ ONCE (owner, 2026-11-19: "read only the two works, read their facets, give them to the
     * models"): of the items [members] — every item of one work, of the screen of a work and of the site's page alike —
     * every one's own values on its site and its chances of the [wanted] facets (all when null): read once a source,
     * one chain of the models for all of its items; every step told to [laps].
     */
    fun membersRead(
        type: TypeStore,
        members: Collection<ItemKey>,
        wanted: Collection<String>?,
        laps: Laps = Laps(),
    ): MembersRead {
        val facets = HashMap<ItemKey, Map<String, List<String>>>()
        val chances = HashMap<ItemKey, Map<String, Map<ValueKey, Chance>>>()
        members
            .groupBy { it.source }
            .forEach { (source, items) ->
                val s = type.source(source) ?: return@forEach
                val ids = items.map { it.id }
                s.items.facetsOf(ids).forEach { (id, f) -> facets[ItemKey(source, id)] = f }
                val within = laps.within("$source:")
                val made =
                    if (wanted == null) suggestions.chances(s, ids, laps = within)
                    else suggestions.chancesOf(s, ids, wanted)
                laps.restart()
                made.forEach { (id, c) -> chances[ItemKey(source, id)] = c }
            }
        return MembersRead(facets, chances)
    }

    /**
     * The values and the chances of the [work] with those of its [others] items added, in the facets the model works
     * out ([wanted] of them, all when null): a value given by more than one, by the likeliest.
     */
    private fun withOthers(
        store: SourceStore,
        others: List<ItemKey>,
        work: WorkValues,
        wanted: Collection<String>?,
        read: MembersRead,
    ): WorkValues {
        val wantedFacets = store.schema.facets.filter { wanted == null || it.key in wanted }
        val worked = wantedFacets.filter { it.infer }.map { it.key }
        val chanced = wantedFacets.filter { it.infer || it.suggest }.map { it.key }
        val values = LinkedHashMap(work.site)
        val likely = HashMap(work.chances.orEmpty())
        val given = work.given?.let { LinkedHashMap(it) }
        others.forEach { m ->
            val theirs = store.kinds.keysOf(read.facets[m].orEmpty())
            val made = read.chances[m].orEmpty()
            val kept = read.given?.get(m).orEmpty()
            worked.forEach { facet -> theirs[facet]?.let { values[facet] = (values[facet].orEmpty() + it).distinct() } }
            chanced.forEach { facet -> made[facet]?.let { likelier(likely, facet, it) } }
            if (given != null)
                worked.forEach { facet -> kept[facet]?.let { given[facet] = (given[facet].orEmpty() + it).distinct() } }
        }
        return WorkValues(values, likely, work.bySite, work.lets, given)
    }

    /** Of the [facet], each of the chances [made] by another item put in [likely] where likelier than its own. */
    private fun likelier(
        likely: MutableMap<String, Map<ValueKey, Chance>>,
        facet: String,
        made: Map<ValueKey, Chance>,
    ) {
        made.forEach { (value, chance) ->
            val own = likely[facet].orEmpty()
            if ((own[value]?.chance ?: -1.0) < chance.chance) likely[facet] = own + (value to chance)
        }
    }
}
