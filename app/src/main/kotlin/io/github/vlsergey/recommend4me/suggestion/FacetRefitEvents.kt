package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.character.CharacterRelationChangeEvent
import io.github.vlsergey.recommend4me.correction.WorkFieldChangeEvent
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagChangeEvent
import io.github.vlsergey.recommend4me.universe.UniverseChangeEvent
import java.time.Instant
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/**
 * WHAT THE MODELS OF THE FACETS LEARN FROM CHANGED: the user's answers — dating the facet answered on of every source
 * of the work ([FacetInputDates.answered]): its model and those after it fitted, the others current — and the
 * dictionaries the user changed — every facet of the sources reading them ([FacetRefits.everyFacetChanged]) —, each
 * planning the refit of its source's facets after the quiet ([FacetRefits.changed]), its reason a key the interface
 * words. What the works' items changed is told apart ([FacetRefitItemEvents]).
 */
@Component
internal class FacetRefitEvents(private val refits: FacetRefits, private val stores: Stores) {
    /** Models of the source's facets searched anew: the facets after them in the chain fitted again of their values. */
    @EventListener fun searched(event: FieldModelSearchEvent) = refits.changed(event.source, "chances")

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
        val works = store.works.ofItems(store.id, event.itemIds).values.toSet()
        val sources =
            store.works
                .itemsOf(works, stores.typeOf(store.id).sources.map { it.id })
                .values
                .flatMap { items -> items.map { it.source } }
                .toSet() + store.id
        sources.forEach { source ->
            stores.source(source)?.facetDates?.answered(event.facet, at)
            refits.changed(source, "answer")
        }
    }
}
