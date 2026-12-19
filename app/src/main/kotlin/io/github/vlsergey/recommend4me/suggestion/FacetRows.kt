package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.matrix.Matrix
import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.value.ValueKey
import java.util.IdentityHashMap

/**
 * One portion handed from counting to fitting. The labels and context are already numbered locally. Only the facet's
 * own drafts are needed for calibration. Its preloaded inputs carry no card allocations.
 */
internal class PortionCount(
    val values: Set<String>,
    val context: TaskContext,
    val castTexts: Set<String>,
    private val rows: FacetRows,
    private val keys: Array<String>,
    private val drafts: Map<Long, Map<ValueKey, Chance>>,
    private val inputs: PreloadedInputs,
) {
    fun prepare(store: SourceStore, facet: FacetDef, side: ValueSide): FittingPortion {
        val places = IntArray(keys.size) { side.index[keys[it]] ?: -1 }
        val mapped = rows.translated(places)
        return FittingPortion(
            mapped.data(store, facet, side, null, context, emptyList(), BooleanArray(rows.ids.size)),
            drafts,
            inputs,
        )
    }
}

/** The facet's labels, restrictions and examples, in work order. Vectors are attached for one walk only. */
internal class FacetRows(
    val ids: List<Long>,
    private val folds: LongArray,
    private val taken: InputsTaken,
    private val complete: BooleanArray,
    private val assigned: List<IntArray>,
    private val confirmed: List<IntArray>,
    private val denied: List<IntArray>,
    private val allowed: List<IntArray?>,
    private val barred: List<IntArray>,
    private val examples: List<IntArray>,
    private val held: List<IntArray>,
    private val yes: List<IntArray>,
    private val no: List<IntArray>,
) {
    /** Keep order, sharing and the distinction between no restriction and an empty choice. */
    fun translated(places: IntArray): FacetRows {
        fun map(row: IntArray): IntArray {
            if (row.isEmpty()) return row
            val out = IntArray(row.size)
            var n = 0
            for (key in row) {
                val v = places[key]
                if (v >= 0) out[n++] = v
            }
            return if (n == out.size) out else out.copyOf(n)
        }
        val shared = IdentityHashMap<IntArray, IntArray>()
        fun once(row: IntArray) = shared.getOrPut(row) { map(row) }
        return FacetRows(
            ids,
            folds,
            taken,
            complete,
            assigned.map(::map),
            confirmed.map(::map),
            denied.map(::map),
            allowed.map { it?.let(::once) },
            barred.map(::once),
            examples.map(::map),
            held.map(::map),
            yes.map(::map),
            no.map(::map),
        )
    }

    /** Only now are all possible values known, including those first encountered in a later portion. */
    private fun rejected(single: Boolean, size: Int): List<IntArray> =
        ids.indices.map { i ->
            if (!complete[i] && (!single || assigned[i].isEmpty())) denied[i]
            else {
                val own = assigned[i]
                val exclude = if (own.size > 1) own.toHashSet() else null
                val candidates = allowed[i]
                val out = IntArray(candidates?.size ?: size)
                var n = 0
                for (k in out.indices) {
                    val v = candidates?.get(k) ?: k
                    if (!(exclude?.contains(v) ?: (v in own))) out[n++] = v
                }
                if (n == out.size) out else out.copyOf(n)
            }
        }

    /** Both scoring and fitting finish a portion here, using the same order and the same closed-world labels. */
    fun data(
        store: SourceStore,
        facet: FacetDef,
        side: ValueSide?,
        kept: KeptValues?,
        context: TaskContext,
        inputs: List<InputBlock>,
        encoded: BooleanArray,
    ): FacetData {
        val values = kept?.keys ?: checkNotNull(side).values
        val rejected = rejected(facet.key in store.singleFacets, values.size)
        val task =
            SuggestionTask(
                itemIds = ids.toLongArray(),
                foldKeys = folds,
                inputs = inputs,
                values = side?.names ?: kept?.names ?: Matrix(values.size, 0),
                valueKeys = values,
                firstValueRow = kept?.names?.let { values.size - it.rows } ?: 0,
                assigned = assigned,
                confirmed = confirmed,
                rejected = rejected,
                context = side?.columnsOf(context) ?: context.of,
                contextKeys = side?.contextKeys ?: context.keys,
                allowed = allowed,
                barred = barred,
                groupings = side?.groupings ?: kept?.groupings.orEmpty(),
                lackWeight = 0.0,
                examples = examples,
                drafts = List(ids.size) { IntArray(0) },
                draftWeight = 0.0,
                hints = side?.hints.orEmpty(),
                hintTexts = side?.hintTexts ?: Matrix(0, 0),
            )
        return FacetData(
            ids,
            values,
            task,
            held,
            complete,
            encoded,
            yes,
            ids.indices.map { if (complete[it]) rejected[it] else no[it] },
            values.map { store.kinds.read(facet.key, it) },
            taken,
        )
    }
}
