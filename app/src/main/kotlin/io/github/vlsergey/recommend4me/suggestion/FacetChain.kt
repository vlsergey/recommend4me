package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.cast.CastReading
import io.github.vlsergey.recommend4me.cast.SaidCast
import io.github.vlsergey.recommend4me.cast.SaidLines
import io.github.vlsergey.recommend4me.cast.WorkCasts
import io.github.vlsergey.recommend4me.database.DatabaseRefused
import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.draft.WorkDraft
import io.github.vlsergey.recommend4me.draft.WorkDrafts
import io.github.vlsergey.recommend4me.encoder.TextEncoder
import io.github.vlsergey.recommend4me.item.EveryItemFacets
import io.github.vlsergey.recommend4me.laps.Laps
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.value.ValueKey
import org.springframework.stereotype.Component

/** [WorkChances] as they are made, a facet after another. */
internal typealias MadeChances = HashMap<Long, HashMap<String, Map<ValueKey, Chance>>>

/**
 * THE CHAIN OF THE FACETS: the chances of works made in memory by the models kept, a facet after another, in the order
 * of [facetsOf] — each reading as its context the values the site and the user give of every other facet and the values
 * the model gives of the facets before it, made in the same reading; of every facet what a work is shown with
 * ([ShownChances.keep]). Nothing waits for a refit, no chance is written of a work (user, 2026-10-15); the values the
 * models give every work are kept in the index of the list alone ([WorkModelValues],
 * [io.github.vlsergey.recommend4me.worklist.WorkFields]), and a pass reads those of the facets before the one it works
 * out made now by their models, just fitted ([before]).
 *
 * EVERY FACET READ, THEN WORKED OUT WITH THE DATABASE REFUSED (user, 2026-11-12): the works are read as the reading
 * begins ([WorksRead]); of every facet its model kept, the dictionary's word on its values ([Vocabulary]) and the
 * works' lines are read before it — what they are read of is the chances of the facets before it — and its chances are
 * made of what was read alone ([DatabaseRefused]). A work is scored by the model kept and its own features
 * ([FacetSuggester.scoring]): no other work of the source read.
 */
@Component
internal class FacetChain(
    private val plugins: Plugins,
    private val vocabularies: FacetVocabularies,
    private val passes: WorkPasses,
    /** How the facets read the works' lines of characters and pairings ([linesOf]). */
    val casts: CastReading,
) {
    /**
     * The facets the model works on, in the order of the chain they are worked out in: those it gives values of first —
     * their values are the context of the others, the characters are of the universes given before them, the pairings
     * of the characters — in the order of the schema.
     */
    fun facetsOf(store: SourceStore): List<FacetDef> =
        store.schema.facets.filter { it.suggest || it.infer }.sortedBy { !it.infer }

    /**
     * THE CHANCES OF THE WORKS [ids] made now in memory by the models kept, down the chain of the facets; of the facets
     * up to [through] alone when given (none when the source works out no such facet). Of every facet the values shown:
     * had, rejected, given as examples, likely, and the likeliest others offered; the drafts of the layer among them
     * ([Chance.draftedFrom]). A facet never fitted has no chances, its drafts alone. Nothing is written, nothing waited
     * for: never in the queue of the computations — the marking of a work waits for nothing (user, 2026-10-15).
     * [known]: the site's values and the user's answers of the works, read already by the reading this serves.
     */
    fun chances(
        store: SourceStore,
        ids: Collection<Long>,
        through: String? = null,
        laps: Laps = Laps(),
        known: EveryItemFacets? = null,
    ): WorkChances {
        val facets = facetsOf(store)
        val upTo = if (through == null) facets.size else facets.indexOfFirst { it.key == through } + 1
        return chain(store, ids, upTo, laps, known)
    }

    /**
     * [chances] of the [wanted] facets alone — those on a card, those the model of the grades reads: the chain down to
     * the last of them. [laps]: the time of every step of it.
     */
    fun chancesOf(
        store: SourceStore,
        ids: Collection<Long>,
        wanted: Collection<String>,
        laps: Laps,
        known: EveryItemFacets?,
    ): WorkChances =
        facetsOf(store).lastOrNull { it.key in wanted }?.let { chances(store, ids, it.key, laps, known) }
            ?: seeded(draftsOf(store, ids, known))

    /**
     * The chances of the works [ids] of the first [upTo] facets of the chain: a portion of [TaskPortions.MOST] works at
     * most read at a time.
     */
    fun chain(
        store: SourceStore,
        ids: Collection<Long>,
        upTo: Int,
        laps: Laps = Laps(),
        known: EveryItemFacets? = null,
    ): MadeChances {
        val encoder = plugins.textEncoder()
        if (encoder == null || ids.isEmpty()) return seeded(draftsOf(store, ids, known))
        val models = preload(store, upTo)
        val made = MadeChances()
        ids.distinct().chunked(TaskPortions.MOST).forEach { portion ->
            passes.worksRead(store, encoder, portion, card = true, known = known).use {
                made += before(store, encoder, it, models, models.lines(store, it), laps)
            }
        }
        return made
    }

    /** All model steps and the shared cast lines are ready before work on this portion starts. */
    fun before(
        store: SourceStore,
        encoder: TextEncoder,
        read: WorksRead,
        models: Preloaded,
        lines: List<SaidCast>,
        laps: Laps = Laps(),
    ): MadeChances {
        val drafts = read.drafts
        laps.lap("drafts", drafts.size)
        val made = seeded(drafts)
        models.steps.forEach { model ->
            val facet = model.facet
            val own = laps.within(facet.key)
            val scored = scored(store, model, encoder, read, made, lines, own) ?: return@forEach
            DatabaseRefused.during(computation(store, facet)) {
                scored.scores.use {
                    ShownChances.keep(
                        made,
                        facet,
                        scored.data,
                        it,
                        laps = own,
                        calibration = scored.calibration,
                        groups = scored.groups,
                    )
                }
                own.lap("kept", scored.data.ids.size)
            }
            // The tags above those the model gave read before they are put in the context: of the database
            read.readAbove(facet.key, made)
            DatabaseRefused.during(computation(store, facet)) { read.given(store, facet.key, made) }
            own.lap("context")
            laps.restart()
        }
        return made
    }

    /**
     * The chances of a facet's works as the model scores them: the task they are of, its scores, the vocabulary read.
     */
    class Scored(
        val data: FacetData,
        val scores: SuggestionScores,
        val vocabulary: Vocabulary?,
        /** How the facet's chances are made true to the user's answers ([Calibration]); null: the suggester's own. */
        val calibration: Calibration?,
        /**
         * Of a facet of tags, the group of each of the model's values by the tag's number, a work offered so many of
         * each ([ModelValues.OFFERED]); null of any other facet.
         */
        val groups: Map<Long, String>?,
    )

    /** Ordered, fully prepared models for one pass. The source's cast entries are read once per portion. */
    class Preloaded(val steps: List<Model>, private val entries: String?) {
        fun lines(store: SourceStore, read: WorksRead): List<SaidCast> =
            if (entries == null) emptyList() else WorkCasts.read(store, entries, read.ids, read.site)
    }

    class Model
    private constructor(
        store: SourceStore,
        val facet: FacetDef,
        suggester: FacetSuggester,
        kept: KeptScoring,
    ) {
        val values = kept.values
        val calibration = kept.calibration
        val tags = TagKeys.tags(values).asList()
        val groups = if (facet.key in store.tagFacets) store.tags.sorts.groupsOf(tags) else null
        val score = DatabaseRefused.during(computation(store, facet)) { suggester.prepareScoring(kept.bytes) }

        companion object {
            fun read(store: SourceStore, facet: FacetDef, suggester: FacetSuggester): Model? =
                store.suggestions
                    .scoring(facet.key)
                    ?.takeIf { it.suggester == suggester.id }
                    ?.let { Model(store, facet, suggester, it) }
        }
    }

    /** Read and unpack the preceding models in chain order before starting any portion workers. */
    fun preload(store: SourceStore, upTo: Int, target: FacetDef? = null): Preloaded {
        val steps =
            facetsOf(store).take(upTo).mapNotNull { facet ->
                val suggester = plugins.suggester(store.id, facet.key) ?: return@mapNotNull null
                Model.read(store, facet, suggester)
            }
        val lines = (target != null && casts.reads(store, target)) || steps.any { casts.reads(store, it.facet) }
        return Preloaded(steps, if (lines) WorkCasts.facetOf(store) else null)
    }

    /**
     * THE FACET'S CHANCES OF THE WORKS OF [read] BY ITS MODEL KEPT ([FacetSuggester.scoring]): the model, the values
     * each work may have and the site's examples ([FacetVocabularies.vocabularyOf]: no name of any value, no group, the
     * model knows them) and the works' lines read; the task of the works' own features made of them and scored with the
     * database refused. Null when the facet was never fitted, the model is not of its suggester or of the works'
     * inputs, or the works have no value to choose from.
     */
    fun scored(
        store: SourceStore,
        facet: FacetDef,
        suggester: FacetSuggester,
        encoder: TextEncoder,
        read: WorksRead,
        made: WorkChances,
    ): Scored? {
        val model = Model.read(store, facet, suggester) ?: return null
        val entries = if (casts.reads(store, facet)) WorkCasts.facetOf(store) else null
        val lines = if (entries == null) emptyList() else WorkCasts.read(store, entries, read.ids, read.site)
        return scored(store, model, encoder, read, made, lines)
    }

    fun scored(
        store: SourceStore,
        model: Model,
        encoder: TextEncoder,
        read: WorksRead,
        made: WorkChances,
        casts: List<SaidCast>,
        laps: Laps = Laps(),
    ): Scored? {
        val facet = model.facet
        val vocabulary =
            vocabularies.vocabularyOf(
                store,
                facet,
                read.ids,
                made,
                read.characters,
                read.answers,
                Which.of(model.tags),
                site = read.site,
            )
        val lines = linesOf(store, facet, vocabulary, casts)
        // The model's values and those of the works it was not made of, their names read now
        val values = KeptValues.of(store, facet, model.values, read, vocabulary, encoder)
        laps.lap("vocabulary")
        return DatabaseRefused.during(computation(store, facet)) {
            val data =
                FacetData.load(
                    store,
                    facet,
                    encoder,
                    read,
                    made,
                    vocabulary,
                    kept = values,
                    cast = lines,
                    laps = laps,
                )
            if (data.values.isEmpty()) null
            else
                model
                    .score(data.task)
                    ?.let { Scored(data, it, vocabulary, model.calibration, model.groups) }
                    .also { laps.lap("scored", data.values.size) }
        }
    }

    /** The drafts of the layer of the works [ids], of their site's values [known] already when given. */
    private fun draftsOf(store: SourceStore, ids: Collection<Long>, known: EveryItemFacets?) =
        WorkDrafts.of(store, ids, known?.site ?: store.items.facetsOf(ids))

    /** The drafts of the layer of some works as their chances: 1, marked so, till the model gives its own. */
    fun seeded(drafts: Map<Long, List<WorkDraft>>): MadeChances {
        val made = MadeChances()
        drafts.forEach { (id, list) ->
            list
                .groupBy { it.facet }
                .forEach { (facet, drafts) ->
                    made.getOrPut(id) { HashMap() }[facet] =
                        FewChances(
                            drafts
                                .associateBy { it.key }
                                .values
                                .map { d -> Chance(id, facet, d.key, had = false, chance = 1.0, draftedFrom = d.from) }
                                .toTypedArray()
                        )
                }
        }
        return made
    }

    /** The vectors a facet needs of the already prepared lines, before scoring. */
    fun linesOf(store: SourceStore, facet: FacetDef, vocabulary: Vocabulary?, lines: List<SaidCast>): SaidLines? =
        casts.asked(store, facet, vocabulary)?.said(lines)

    companion object {
        /** The name of the computation of the [facet]'s chances, as a refusal of the database tells it. */
        fun computation(store: SourceStore, facet: FacetDef) = "the chances of ${store.id}/${facet.key}"
    }
}
