package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.cast.SiteItemCastEncodeEvent
import io.github.vlsergey.recommend4me.character.CharacterRelationChangeEvent
import io.github.vlsergey.recommend4me.correction.WorkFieldChangeEvent
import io.github.vlsergey.recommend4me.item.WorkChangeEvent
import io.github.vlsergey.recommend4me.part.SiteItemChapterChangeEvent
import io.github.vlsergey.recommend4me.part.SiteItemChapterVectorChangeEvent
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagChangeEvent
import io.github.vlsergey.recommend4me.textvector.SiteItemTextVectorChangeEvent
import io.github.vlsergey.recommend4me.universe.UniverseChangeEvent
import java.time.Instant
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/**
 * WHAT THE MODELS OF THE FACETS LEARN FROM CHANGED: the user's answers — dating the facet answered on of every source
 * of the work ([FacetInputDates.answered]): its model and those after it fitted, the others current — and the
 * dictionaries the user changed — every facet of the sources reading them ([FacetRefits.everyFacetChanged]) —, each
 * planning the refit of its source's facets after the quiet ([FacetRefits.changed]), its reason a key the interface
 * words; and of no word of the user's the items the sites wrote, their texts' vectors, their parts, the names of their
 * casts — counted beside the models, every facet fitted again at a hundredth of the works they learnt of
 * ([FacetRefits.counted]; owner, 2026-11-24: a chapter of a rated work read fitted them again, and every work's fields
 * were made anew). The models learn of the works the user marked — of the answers on their values — and calibrate on
 * the works rated (docs/computations.md, 5 and 7): a change of a work the user neither answered on nor rated changes
 * nothing they learn of, and plans no refit (owner, 2026-11-19: "I hope the chapters read influence the training only
 * if those works were marked or rated").
 */
@Component
internal class FacetRefitEvents(private val refits: FacetRefits, private val stores: Stores) {
    /** The user's word on the items: fitted after the quiet; what the site wrote of them: counted. */
    @EventListener
    fun itemsChanged(event: WorkChangeEvent) {
        if (event.bySite) ofLearnt(event.source, event.ids, "items")
        else if (learnt(event.source, event.ids) > 0) refits.everyFacetChanged(event.source, "items")
    }

    @EventListener
    fun textVectorsChanged(event: SiteItemTextVectorChangeEvent) = ofLearnt(event.source, event.ids, "texts")

    @EventListener
    fun chapterVectorsChanged(event: SiteItemChapterVectorChangeEvent) = ofLearnt(event.source, event.ids, "parts")

    @EventListener fun partsSaved(event: SiteItemChapterChangeEvent) = ofLearnt(event.source, event.ids, "parts")

    /** The names of the works' casts encoded: the models of the characters and pairings read them. */
    @EventListener fun castNamesEncoded(event: SiteItemCastEncodeEvent) = ofLearnt(event.source, event.ids, "castNames")

    /**
     * The dictionary of the universes changed — what the models of the characters and the universes choose from —:
     * every source of a type with universes refitted.
     */
    @EventListener(UniverseChangeEvent::class)
    fun universesChanged() =
        stores.types
            .filter { it.type.universes }
            .flatMap { it.sources }
            .forEach { refits.everyFacetChanged(it.id, "universes") }

    /**
     * A character merged into another or parted from it ([CharacterRelationChangeEvent]): the answers on it learnt as
     * another's, the characters the models choose from other — every source of a type with universes refitted, whether
     * a work of it was answered on or not.
     */
    @EventListener(CharacterRelationChangeEvent::class)
    fun charactersRelated() =
        stores.types
            .filter { it.type.universes }
            .flatMap { it.sources }
            .forEach { refits.everyFacetChanged(it.id, "characters") }

    /**
     * The tags of the type changed — their hierarchy, a binding, one ignored —: what a pass of the facets reads of them
     * (the links of a facet of tags, the tags above a model's own in its context) is other, whether a work of them was
     * answered on or not (#50): every source of the type refitted after the quiet.
     */
    @EventListener
    fun tagsChanged(event: TagChangeEvent) =
        stores.type(event.type)?.sources?.forEach { refits.everyFacetChanged(it.id, "tags") }

    /**
     * The user's answer on a work's value: what the models of the facet learn from, of every source with an item of the
     * work — the answer is the work's, every item of it sees it.
     */
    @EventListener
    fun answered(event: WorkFieldChangeEvent) {
        val store = stores.source(event.source) ?: return
        val at = Instant.now()
        val work = store.works.ofItems(store.id, listOf(event.itemId))[event.itemId]
        val sources =
            work
                ?.let { w -> store.works.itemsOf(listOf(w), stores.typeOf(store.id).sources.map { it.id })[w] }
                ?.map { it.source }
                ?.toSet()
                .orEmpty() + store.id
        sources.forEach { source ->
            stores.source(source)?.facetDates?.answered(event.facet, at)
            refits.changed(source, "answer")
        }
    }

    /**
     * The items [ids] of the [source] changed by no word of the user's, for the [reason]: those of works the user
     * answered on or rated counted.
     */
    private fun ofLearnt(source: String, ids: Collection<Long>, reason: String) =
        refits.counted(source, reason, learnt(source, ids))

    /**
     * How many of the items [ids] of the [source] are of works the user answered on or rated: what the models learn.
     */
    private fun learnt(source: String, ids: Collection<Long>): Int {
        val s = stores.source(source) ?: return 0
        val learnt =
            s.corrections.facetsOf(ids).filterValues { it.isNotEmpty() }.keys +
                s.ratings.ofItems(ids).map { it.itemId } +
                s.interest.ofItems(ids).keys
        return ids.count { it in learnt }
    }
}
