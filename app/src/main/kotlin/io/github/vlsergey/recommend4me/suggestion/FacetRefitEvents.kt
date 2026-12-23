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
 * of the work ([FacetInputDates.answered]) — and each dictionary dated once in its own store. The queue receives one
 * request per content type. What the works' items changed is told apart ([FacetRefitItemEvents]).
 */
@Component
internal class FacetRefitEvents(private val refits: FacetRefits, private val stores: Stores) {
    /** Models of the source's facets searched anew: the facets after them in the chain fitted again of their values. */
    @EventListener fun searched(event: FieldModelSearchEvent) = refits.changed(event.source, "chances")

    @EventListener(UniverseChangeEvent::class)
    fun universesChanged() {
        stores.dictionaryDates.universesChanged(Instant.now())
        stores.types.filter { it.type.universes }.forEach { refits.schedule(it.type.id, "universes") }
    }

    @EventListener(CharacterRelationChangeEvent::class)
    fun charactersRelated() {
        stores.dictionaryDates.charactersChanged(Instant.now())
        stores.types.filter { it.type.universes }.forEach { refits.schedule(it.type.id, "characters") }
    }

    /** The vocabulary can change even when no work was answered on (#50). */
    @EventListener
    fun tagsChanged(event: TagChangeEvent) {
        stores.dictionaryDates.tagsChanged(event.type, Instant.now())
        refits.schedule(event.type, "tags")
    }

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
