package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.encoder.TextEncoder
import io.github.vlsergey.recommend4me.item.EveryItemFacets
import io.github.vlsergey.recommend4me.matrix.CardSource
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.universe.CharactersRead
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import io.github.vlsergey.recommend4me.worklist.ListWorkDates
import io.github.vlsergey.recommend4me.worklist.WorkDatum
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
    private val lists: ListIndexes,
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
        ) { read ->
            changedOf(store, read)
        }
    }

    /**
     * The inputs alone of the works [ids] — [TaskPortions.MOST] of them at most —, put on the card when there is one:
     * of a task made of the rest of them once ([FittingPortion]), its inputs read at every walk over it.
     */
    fun inputsOf(store: SourceStore, encoder: TextEncoder, ids: List<Long>): WorkInputs {
        check(ids.size <= TaskPortions.MOST) {
            "${store.id}: the inputs of ${ids.size} works at once refused, a portion holds ${TaskPortions.MOST}"
        }
        return WorkInputs.read(
            store,
            ids,
            encoder,
            plugins.imageEncoder()?.id,
            stores.typeOf(store.id).embeddings.ids(),
            cards.getIfAvailable()?.cublas(),
        )
    }

    /**
     * Of the works of the items [ids] of the [store], when what their chances are made of last changed, milliseconds:
     * their texts and their chapters as the site gives them (the source's dates), the user's word on them and which
     * items are one work (the dictionaries'), the vectors of their texts and the windows of their chapters (the index
     * of the list's) — the latest of them; none of a work never dated. Not the date of the site's other fields: it
     * moves with what no model reads — the site's counts of comments and bookmarks — and with what the application
     * itself changes of the work's values — a tag merged, an entry bound —, every facet of the source fitted again for
     * it; the values of those fields are in the print themselves ([WorkBases.facets]), each facet's by its own.
     */
    private fun changedOf(store: SourceStore, ids: List<Long>): Map<Long, Long> {
        val out = HashMap<Long, Long>()
        fun at(id: Long, date: Long?) {
            if (date != null) out.merge(id, date, ::maxOf)
        }
        store.changes.of(ids).forEach { (id, dates) -> OWN.forEach { at(id, dates[it]) } }
        val type = stores.typeOf(store.id)
        type.works.datesOf(store.id, ids).forEach { (id, dates) -> WORDS.forEach { at(id, dates[it]) } }
        ListWorkDates.of(lists.of(type.id), store.id, ids, MADE).forEach { (id, date) -> at(id, date) }
        return out
    }

    private companion object {
        /** What the site says of a work in words: its texts and its chapters. */
        private val OWN = listOf(WorkDatum.ITEM_TEXT_FIELDS, WorkDatum.ITEM_CHAPTER_TEXTS)

        /** The user's word on a work, and which items are one work. */
        private val WORDS = listOf(WorkDatum.USER_VALUE_ANSWERS, WorkDatum.WORK_ITEMS)

        /** What the stages make of a work: the vectors of its texts, the windows of its chapters. */
        private val MADE = listOf(WorkDatum.TEXT_FIELD_VECTORS, WorkDatum.CHAPTER_WINDOW_VECTORS)
    }

    /**
     * The works [ids], [TaskPortions.MOST] of them at a time in the order of their ids: the same works in the same
     * portions at every walk, a few works of a pass — those it learns of —, never every one.
     */
    fun forEachPortion(ids: Collection<Long>, action: (List<Long>) -> Unit) = portionsOf(ids).forEach(action)

    /** The works [ids] in the portions [forEachPortion] goes over: [TaskPortions.MOST] of them, by their ids. */
    fun portionsOf(ids: Collection<Long>): List<List<Long>> = ids.distinct().sorted().chunked(TaskPortions.MOST)

    /** The characters of the dictionary of the [store]'s type, for one operation to read once ([CharactersRead]). */
    fun charactersRead(store: SourceStore) = CharactersRead(stores.typeOf(store.id).universes)
}
