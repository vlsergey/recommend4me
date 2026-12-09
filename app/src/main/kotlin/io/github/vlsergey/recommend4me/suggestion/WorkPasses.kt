package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.encoder.TextEncoder
import io.github.vlsergey.recommend4me.item.EveryItemFacets
import io.github.vlsergey.recommend4me.matrix.CardSource
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.CharactersRead
import org.springframework.beans.factory.ObjectProvider
import org.springframework.stereotype.Component

/**
 * A PASS OVER THE WORKS OF A SOURCE, A PORTION AT A TIME: what every facet of a portion reads alike ([WorksRead]) — the
 * dictionary's characters among it — and the card its inputs are put on. NO PASS HOLDS MORE THAN [TaskPortions.MOST]
 * WORKS (user, 2026-11-17): of ficbook's 1.39 million works a pass holding every work filled the memory of 12 GB; the
 * works a pass reads are read [forEachPortion], [TaskPortions.MOST] of them at a time, in the order of their ids.
 */
@Component
internal class WorkPasses(
    private val stores: Stores,
    private val plugins: Plugins,
    /** The card, when the launch asks for it: the inputs of a portion put there for its facets ([WorksRead]). */
    private val cards: ObjectProvider<CardSource>,
) {

    /**
     * What the facets of the works [ids] read alike — [TaskPortions.MOST] of them at most: a reading of more refused,
     * the memory holds a portion. [card]: their inputs put on the card for their facets, freed as it is closed; never
     * of a task handed out. [inputs]: false — their vectors not read, of a reading of their values alone. [known]:
     * their site's values and the user's answers read already by the reading this serves.
     */
    fun worksRead(
        store: SourceStore,
        encoder: TextEncoder,
        ids: Collection<Long>,
        characters: CharactersRead = charactersRead(store),
        card: Boolean = false,
        inputs: Boolean = true,
        known: EveryItemFacets? = null,
    ): WorksRead {
        check(ids.size <= TaskPortions.MOST) {
            "${store.id}: a reading of ${ids.size} works at once refused, a portion holds ${TaskPortions.MOST}"
        }
        return WorksRead(
            store,
            encoder,
            plugins.imageEncoder()?.id,
            stores.typeOf(store.id).embeddings.ids(),
            ids,
            characters,
            if (card && inputs) cards.getIfAvailable()?.cublas() else null,
            inputs,
            known,
        )
    }

    /**
     * The works [ids], [TaskPortions.MOST] of them at a time in the order of their ids: the same works in the same
     * portions at every walk, a few works of a pass — those it learns of —, never every one.
     */
    fun forEachPortion(ids: Collection<Long>, action: (List<Long>) -> Unit) =
        ids.distinct().sorted().chunked(TaskPortions.MOST).forEach(action)

    /** The characters of the dictionary of the [store]'s type, for one operation to read once ([CharactersRead]). */
    fun charactersRead(store: SourceStore) = CharactersRead(stores.typeOf(store.id).universes)
}
