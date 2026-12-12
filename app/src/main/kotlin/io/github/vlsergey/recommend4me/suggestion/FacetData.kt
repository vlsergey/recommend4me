package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.cast.SaidLines
import io.github.vlsergey.recommend4me.encoder.TextEncoder
import io.github.vlsergey.recommend4me.laps.Laps
import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.value.ValueKey

/**
 * Everything of one facet of some works a suggester is handed — a portion of a pass, or the works of a request — read
 * in one pass per table: every item with its texts in every view and its values, the values chosen from, the values of
 * the item's other facets as its context.
 */
internal class FacetData(
    val ids: List<Long>,
    val values: List<String>,
    val task: SuggestionTask,
    /**
     * The values each item has of the facet itself — the site's, the user's answers over them: not the examples the
     * model learns from besides.
     */
    val held: List<IntArray>,
    /** Whether the user said each item's values of the facet are all named: it is given no other. */
    val complete: BooleanArray,
    /**
     * Whether the model judges each item: one of its texts encoded at least ([WorksRead.encoded]). An item with none —
     * captured just now, its texts not encoded yet — has no chance of the model till they are: of its inputs all
     * absent, a state no item it learnt from was in, the model's scores tell nothing — of the tags of a site, every tag
     * more likely than not.
     */
    val judged: BooleanArray,
    /**
     * Of each item, the values of the facet the user said it has ([saidYes]) and has not ([saidNo]), as the user said
     * them — not spread over the values' hierarchy —, of a work said all named every value it has not: what the chances
     * are calibrated by ([Calibration]).
     */
    val saidYes: List<IntArray>,
    val saidNo: List<IntArray>,
    /**
     * Of every one of the task's [values] — the suggester's keys —, the value it is of the facet's kind
     * ([io.github.vlsergey.recommend4me.value.ValueKind.read]): none of a key that is no value of it — of a facet of
     * tags, a word a model fitted before the tags were numbers chooses from —, no chance of which is given back, never
     * offered.
     */
    private val keys: List<ValueKey?>,
    /** How the task takes the inputs of its works ([InputsTaken]): of a task made once, its inputs read anew. */
    private val inputsOf: InputsTaken,
) {
    /** The value [v] of the task as the facet's value; null of one no chance of which is given back. */
    fun keyOf(v: Int): ValueKey? = keys[v]

    /**
     * The task without the inputs of its works, nor a work judged ([judged]): made once and kept for the walks over it
     * ([FittingPortion]), its inputs read anew at each ([withInputs]).
     */
    fun withoutInputs() =
        FacetData(
            ids,
            values,
            task.withInputs(emptyList()),
            held,
            complete,
            BooleanArray(ids.size),
            saidYes,
            saidNo,
            keys,
            inputsOf,
        )

    /**
     * The task with the inputs [raw] of its works read anew: those the facet takes of them ([InputsTaken]), its works
     * judged by them.
     */
    fun withInputs(raw: WorkInputs) =
        FacetData(
            ids,
            values,
            task.withInputs(inputsOf.of(raw.blocks)),
            held,
            complete,
            raw.encoded,
            saidYes,
            saidNo,
            keys,
            inputsOf,
        )

    /** Whether a chance of the value [v] is given back: it is a value of the facet's kind ([keyOf]). */
    fun chanced(v: Int): Boolean = keys[v] != null

    companion object {
        /**
         * THE TASK OF THE WORKS OF [read] — their inputs, values, context are read of them alone — judged among the
         * values of the [side] of a pass, of their names, groups and texts and of its context's columns, or of the
         * scoring kept ([kept]): its values those of the scoring, in its order, without names, groups or texts of them
         * — the scoring knows each; the model reads a task by the keys of its values, its context and its blocks.
         *
         * [modelled]: the values the model gives of the facets before this one in the chain — made in the same reading,
         * or kept of the same pass — and the drafts of the layer; of the others the site's and the user's alone.
         * [allowed], [barred], [examples]: the dictionary's word on the values each work may have, may not after all,
         * is given by the site as examples ([Vocabulary]).
         *
         * [cast]: the works' lines read for the facet, read before, as everything the task is made of besides the
         * works: the task of the chances is made with the database refused
         * ([DatabaseRefused][io.github.vlsergey.recommend4me.database.DatabaseRefused]).
         */
        fun load(
            store: SourceStore,
            facet: FacetDef,
            encoder: TextEncoder,
            read: WorksRead,
            modelled: WorkChances,
            vocabulary: Vocabulary?,
            side: ValueSide? = null,
            kept: KeptValues? = null,
            cast: SaidLines? = null,
            laps: Laps = Laps(),
        ): FacetData =
            FacetRead(
                    store,
                    facet,
                    encoder,
                    read,
                    FacetAsked(modelled, vocabulary, side, kept, cast),
                    laps,
                )
                .data()

        /**
         * What the works of [read] tell of the value side of a pass over the [facet] ([PortionCount]): their values,
         * the keys of their context, the texts of their lines with vectors. Their vectors not read: [read] of their
         * values alone.
         */
        fun count(
            store: SourceStore,
            facet: FacetDef,
            encoder: TextEncoder,
            read: WorksRead,
            modelled: WorkChances,
            vocabulary: Vocabulary?,
            cast: SaidLines?,
        ): PortionCount =
            FacetRead(store, facet, encoder, read, FacetAsked(modelled, vocabulary, null, null, cast), Laps()).counted()
    }
}

/**
 * What a facet's task is read with besides the works ([FacetData.load]): the model's values of the facets before and
 * the drafts ([modelled]), the dictionary's word on the values ([vocabulary]: those each work may have and may not, the
 * site's examples), and the values chosen from — of a pass's value [side], or of the scoring kept ([kept]).
 */
internal class FacetAsked(
    val modelled: WorkChances,
    private val vocabulary: Vocabulary?,
    val side: ValueSide?,
    val kept: KeptValues?,
    /** The site's lines of characters and pairings read for the facet; null of a facet that reads none. */
    val cast: SaidLines?,
) {
    val allowed: ((Long) -> Set<String>?)?
        get() = vocabulary?.allowed

    val barred: ((Long) -> Set<String>)?
        get() = vocabulary?.barred

    val examples: ((Long) -> List<String>)?
        get() = vocabulary?.examples
}
