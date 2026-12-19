package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.cast.TaskCast
import io.github.vlsergey.recommend4me.correction.FacetCorrection
import io.github.vlsergey.recommend4me.encoder.TextEncoder
import io.github.vlsergey.recommend4me.laps.Laps
import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.tag.TagHierarchy
import io.github.vlsergey.recommend4me.textvector.TextVectors
import io.github.vlsergey.recommend4me.value.ValueKey
import java.util.IdentityHashMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.stream.IntStream

/** The values of a work's facets: facet to its values. */
private typealias Facets = Map<String, List<ValueKey>>

/**
 * The facet's values chosen from by their places in the task: the task's keys, the values written out as the suggesters
 * read them ([ValueKey.text]).
 */
internal class ValueIndex
private constructor(
    private val index: Map<String, Int>,
    private val local: ConcurrentHashMap<String, Int>?,
) {
    constructor(values: List<String>) : this(values.withIndex().associate { (i, k) -> k to i }, null)

    /** The final value side is unknown while counting. Record only keys the portion actually uses. */
    constructor() : this(emptyMap(), ConcurrentHashMap())

    private val next = AtomicInteger()

    /** The keys in temporary number order, after all workers returned. */
    fun recorded(): Array<String> {
        val keys = Array(next.get()) { "" }
        checkNotNull(local).forEach { (key, place) -> keys[place] = key }
        return keys
    }

    operator fun get(key: String): Int? = local?.computeIfAbsent(key) { next.getAndIncrement() } ?: index[key]

    /** Sets already have unique keys, including large groups of exclusions. */
    fun of(set: Set<String>): IntArray {
        if (set.isEmpty()) return NONE
        val out = IntArray(set.size)
        var n = 0
        for (key in set) {
            val place = this[key] ?: continue
            out[n++] = place
        }
        return if (n == out.size) out else out.copyOf(n)
    }

    /**
     * The places of the task's keys [list], each once, in their order; a value the task lacks left out. A primitive
     * array of a few, no list of boxed numbers and no set: asked some eight times a work and a facet of every work of a
     * pass.
     */
    fun of(list: Collection<String>): IntArray = placesOf(list) { it }

    /** The places of the values [list] ([of]), each written out as the task's key. */
    fun ofKeys(list: Collection<ValueKey>): IntArray = placesOf(list) { it.text }

    private inline fun <T> placesOf(list: Collection<T>, key: (T) -> String): IntArray {
        if (list.isEmpty()) return NONE
        val out = IntArray(list.size)
        var n = 0
        for (value in list) {
            val place = this[key(value)] ?: continue
            var seen = false
            for (q in 0 until n) if (out[q] == place) seen = true
            if (!seen) out[n++] = place
        }
        return if (n == out.size) out else out.copyOf(n)
    }

    private companion object {
        private val NONE = IntArray(0)
    }
}

/**
 * ONE FACET OF SOME WORKS READ FOR ITS MODEL ([FacetData.load]): the works' values of it as the site, the user and the
 * drafts give them, the values chosen from — of the value side of a pass ([ValueSide]) or of the scoring kept — the
 * other facets' values as the context ([TaskContext]), the inputs: the task made of them. Or what the works tell of the
 * value side of a pass ([counted]).
 */
internal class FacetRead(
    private val store: SourceStore,
    private val facet: FacetDef,
    private val encoder: TextEncoder,
    private val read: WorksRead,
    private val asked: FacetAsked,
    private val laps: Laps,
) {
    private val ids = read.ids

    /** The facet's task read now, a step after another, the time of each told to the [laps]. */
    fun data(): FacetData {
        val owned = owned()
        laps.lap("corrected")
        val side = asked.side
        val values = asked.kept?.keys ?: checkNotNull(side) { "${facet.key}: a task of no values chosen from" }.values
        val index = side?.index ?: ValueIndex(values)
        val made = rows(index, owned)
        return made.rows.data(store, facet, side, asked.kept, made.context, made.inputs, read.encoded)
    }

    /** A portion as it is read, before its inputs are released. */
    private class ReadRows(val rows: FacetRows, val context: TaskContext, val inputs: List<InputBlock>)

    private fun rows(index: ValueIndex, owned: Owned): ReadRows {
        val made = read.context(store, asked.modelled)
        val own = if (asked.cast == null) emptyList() else TaskContext.keysOf(made, facet.key)
        val taken = InputsTaken.of(ownLine(), asked.cast, ids, own)
        val inputs = taken.own(read.inputs)
        laps.lap("inputs", inputs.size)
        val cast = asked.cast?.let { TaskCast.of(it, ids, inputs, own) }
        val context = if (cast == null) TaskContext.of(made, facet.key) else TaskContext.ofKeys(cast.context)
        laps.lap("context", context.keys.size)
        val rows = labels(index, owned, taken, cast?.named)
        return ReadRows(rows, context, cast?.inputs ?: inputs)
    }

    /**
     * WHAT THE WORKS TELL OF THE VALUE SIDE OF A PASS: every value of the facet the site, the drafts, the site's
     * examples or the user give them, the keys of their context — the site's line read without its vectors: its columns
     * are what is counted —, the texts of their lines with vectors.
     */
    fun counted(): PortionCount {
        val owned = owned()
        val values = HashSet<String>()
        owned.corrected.values.forEach { own -> own[facet.key].orEmpty().forEach { values += it.text } }
        owned.answers.values.forEach { list -> list.forEach { if (it.facet == facet.key) values += it.key.text } }
        val index = ValueIndex()
        val made = rows(index, owned)
        val drafts = ids.mapNotNull { id -> asked.modelled[id]?.get(facet.key)?.let { id to it } }.toMap()
        return PortionCount(
            values,
            made.context,
            asked.cast?.vectors?.keys.orEmpty(),
            made.rows,
            index.recorded(),
            drafts,
            read.preloaded,
        )
    }

    /**
     * What each work has of the facet and was answered of it: its values corrected by the user's answers, the answers
     * with what they say of the tags above and under them, its drafts, and whether the user said its values are all
     * named.
     */
    private fun owned(): Owned {
        val corrections = read.corrections
        // Of a facet of tags, the user's answers with what they say of the tags above and under them
        val hierarchy = read.hierarchies[facet.key]
        val answers =
            if (hierarchy == null) corrections else corrections.mapValues { hierarchy.expand(facet.key, it.value) }
        val within = hierarchy?.let { mapOf(facet.key to it) }.orEmpty()
        // THE USER'S WORD ALONE IS WHAT THE MODEL LEARNS (user, 2026-11-19: "the site does not train the model";
        // "the site's markup is the input, the user's markup the output"): of every work the values the user said it
        // has, with what they say of the tags above and under them. What the site gives the work — of the facet
        // itself, its examples of another — and the drafts of the layer
        // ([WorkDrafts][io.github.vlsergey.recommend4me.draft.WorkDrafts]) are inputs of its pairs ([examplesOf])
        val drafted: Map<Long, List<ValueKey>> =
            read.drafts
                .mapValues { (_, list) -> list.filter { it.facet == facet.key }.map { it.key } }
                .filterValues { it.isNotEmpty() }
        // Of the works the user answered on alone: of the rest, nothing
        val corrected =
            ids.filter { corrections[it] != null }
                .associateWith { id ->
                    TagHierarchy.corrected(emptyMap(), corrections.getValue(id), within, store.singleFacets)
                }
        // An item whose values of the facet are all named: every other value rejected by the user's word
        val allNamed = BooleanArray(ids.size) { facet.key in read.complete[ids[it]].orEmpty() }
        return Owned(corrected, answers, drafted, allNamed, within)
    }

    /** Direct answers for calibration, without hierarchy expansion. */
    private fun said(index: ValueIndex, added: Boolean): List<IntArray> = ids.map { id ->
        index.ofKeys(
            read.corrections[id].orEmpty().filter { it.facet == facet.key && it.added == added }.map { it.key }
        )
    }

    /**
     * What each work has of the facet and was answered of it: its values [corrected] by the user's answers, the
     * [answers] — with what they say of the tags above and under them — its drafts ([drafted]), whether the user said
     * its values are all named ([allNamed]), and the facet's tags under others ([within]).
     */
    private class Owned(
        val corrected: Map<Long, Facets>,
        val answers: Map<Long, List<FacetCorrection>>,
        val drafted: Map<Long, List<ValueKey>>,
        val allNamed: BooleanArray,
        val within: Map<String, TagHierarchy>,
    )

    /**
     * The block of the facet's own line among the inputs of the works, left out of them. A facet of the site's own
     * ([FacetDef.editable] not) has the site's values as its labels: its own line on the site is those values written
     * out, no input of it — as the facet is none of its own context. Whose the values are the facet's definition tells,
     * never the database (owner, 2026-12-09): a facet of the layer the site gives no values of, its line an input as
     * any other.
     */
    private fun ownLine(): String? =
        facet.original?.takeIf { !facet.editable }?.let { TextVectors.blocks(store.id, store.schema)[it]?.first }

    /** A facet's rows, with no reference back to the reading or to the vectors on the card. */
    private fun labels(index: ValueIndex, owned: Owned, taken: InputsTaken, named: List<List<String>>?): FacetRows {
        val assigned = ofEvery(ids.size) { i -> index.ofKeys(owned.corrected[ids[i]]?.get(facet.key).orEmpty()) }
        laps.lap("task: assigned")
        val confirmed = ofEvery(ids.size) { i -> answered(index, owned, i, added = true) }
        val (allowedOf, barredOf) = limits(index)
        val denied = ofEvery(ids.size) { i -> answered(index, owned, i, added = false) }
        laps.lap("task: answered")
        // What the site and the dictionary say of the work, inputs of its pairs: the site's values of the facet, its
        // examples of another facet, the values its line names, the drafts
        val examplesOf =
            ofEvery(ids.size) { i ->
                val id = ids[i]
                index.of(
                    read.siteKeys[id]?.get(facet.key).orEmpty().map { it.text } +
                        asked.examples?.invoke(id).orEmpty() +
                        named?.get(i).orEmpty() +
                        owned.drafted[id].orEmpty().map { it.text }
                )
            }
        laps.lap("task: examples")
        val held = held(owned, index)
        laps.lap("task: held")
        return FacetRows(
            ids,
            LongArray(ids.size) { read.workOf[ids[it]] ?: ids[it] },
            taken,
            owned.allNamed,
            assigned,
            confirmed,
            denied,
            allowedOf,
            barredOf,
            examplesOf,
            held,
            said(index, added = true),
            said(index, added = false),
        )
    }

    /**
     * The values of the facet the user confirmed ([added]) or rejected of the work of row [i], by their places, of the
     * [owned] answers.
     */
    private fun answered(index: ValueIndex, owned: Owned, i: Int, added: Boolean): IntArray =
        index.ofKeys(
            owned.answers[ids[i]].orEmpty().filter { it.facet == facet.key && it.added == added }.map { it.key }
        )

    /**
     * Of every work, the values it may have ([FacetAsked.allowed]) and those of them it may not after all
     * ([FacetAsked.barred]). One array for every work of the same: of a universe's thousands of characters, made once —
     * the works' sets asked side by side, their arrays made a set at a time.
     */
    private fun limits(index: ValueIndex): Pair<List<IntArray?>, List<IntArray>> {
        val allowedSets = ofEvery(ids.size) { i -> asked.allowed?.invoke(ids[i]) }
        val allowedOf =
            IdentityHashMap<Set<String>, IntArray>().let { made ->
                allowedSets.map { a -> a?.let { made.getOrPut(it) { index.of(it) } } }
            }
        laps.lap("task: allowed")
        val barredSets = ofEvery(ids.size) { i -> asked.barred?.invoke(ids[i]) }
        val empty = IntArray(0)
        val barredOf =
            IdentityHashMap<Set<String>, IntArray>().let { made ->
                barredSets.map { set -> if (set == null) empty else made.getOrPut(set) { index.of(set) } }
            }
        laps.lap("task: barred")
        return allowedOf to barredOf
    }

    /**
     * The values a work has of the facet: the site's own, the user's answers over them — what the site gives of another
     * facet and the drafts are given as drafts ([FacetChain.seeded]), shown and filled as the user's word leaves them.
     */
    private fun held(owned: Owned, index: ValueIndex): List<IntArray> =
        ofEvery(ids.size) { i ->
            val id = ids[i]
            index.ofKeys(
                TagHierarchy.corrected(
                        read.siteKeys[id].orEmpty(),
                        read.corrections[id].orEmpty(),
                        owned.within,
                        store.singleFacets,
                    )[facet.key]
                    .orEmpty()
            )
        }
}

/**
 * EVERY WORK'S ARRAY MADE SIDE BY SIDE ON EVERY CORE: each of its own work alone, of what is read already — of
 * fanfics.me's 75 630 works a work after another was 650 ms of the six facets. [n]: the works; [make] the array of the
 * work of a row.
 */
private fun <T> ofEvery(n: Int, make: OfRow<T>): List<T> {
    val out = arrayOfNulls<Any>(n)
    IntStream.range(0, n).parallel().forEach { out[it] = make.of(it) }
    @Suppress("UNCHECKED_CAST")
    return out.asList() as List<T>
}

/** What [ofEvery] makes of the row [of]: the row a number as it is, not boxed as a generic function takes it. */
private fun interface OfRow<T> {
    fun of(i: Int): T
}
