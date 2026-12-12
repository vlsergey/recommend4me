package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.cast.SaidLines
import io.github.vlsergey.recommend4me.correction.FacetCorrection
import io.github.vlsergey.recommend4me.database.DatabaseRefused
import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.encoder.TextEncoder
import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.SourceStore

/**
 * ONE FACET OF A PASS OVER EVERY WORK OF A SOURCE, THE [k]-TH OF ITS CHAIN, A PORTION AT A TIME (user, 2026-11-17: no
 * pass holds more than [TaskPortions.MOST] works). The walk of the works' values ([counted]) reads every portion of the
 * database — its works ([WorksRead]), the dictionary's word on the values each work may have
 * ([FacetVocabularies.vocabularyOf]), the works' lines — and the values the models of the facets before this one give
 * its works ([FacetChain.before]), what the value side is made of ([side]); it hands its portions, those values packed
 * ([ChancesBefore]), to the walk that makes the facet's task of each once ([prepared]); every walk after — as many as
 * its suggester's fitting needs ([FacetPortions]), the one of its chances ([FacetScoring]) — goes over those tasks, the
 * inputs of their works read anew ([withInputs]) (owner, 2026-12-12).
 */
internal class FacetPass(
    val store: SourceStore,
    val facet: FacetDef,
    private val k: Int,
    private val encoder: TextEncoder,
    /** What the pass over the facets of the source read once: the dictionary's characters, the user's word. */
    private val once: SourcePassRead,
    private val reading: FacetReading,
    /** Asked before every portion: throws once the pass is to be given up. */
    private val checkpoint: () -> Unit,
) {
    private val characters = once.characters

    /** What the user said of the works of the source, read once for the pass over its facets. */
    val said: UserWord = once.said

    /**
     * A portion of the pass as the facet reads it: its works [read], the chances before the facet [made] — those the
     * facet's own are put among —, the dictionary's word on the values each work may have [vocabulary], the works'
     * [lines] of characters and pairings.
     */
    class Portion(
        val read: WorksRead,
        val made: MadeChances,
        val vocabulary: Vocabulary?,
        val lines: SaidLines?,
    )

    /**
     * Every portion of the works [only] in turn, in the order of their ids, read whole of the database — the works the
     * model learns of, never every one; [inputs]: their vectors read and put on the card, freed once [action] is done
     * with the portion — false: their values alone, but of a facet after the first in the chain, whose context the
     * facets before it make of the works' inputs ([FacetChain.before]).
     */
    fun forEach(inputs: Boolean, only: Collection<Long>, action: (Portion) -> Unit) =
        reading.passes.forEachPortion(only) { ids ->
            checkpoint()
            val withInputs = inputs || k > 0
            reading.passes.worksRead(store, encoder, ids, characters, card = withInputs, inputs = withInputs).use { read
                ->
                action(portionOf(read, reading.chain.before(store, encoder, read, k)))
            }
        }

    /** The portion of the works [read], of the chances [made] before the facet. */
    private fun portionOf(read: WorksRead, made: MadeChances): Portion {
        val vocabulary =
            reading.vocabularies.vocabularyOf(
                store,
                facet,
                read.ids,
                made,
                characters,
                read.answers,
                Which.every(once.type.reads),
                site = read.site,
            )
        return Portion(read, made, vocabulary, reading.chain.linesOf(store, facet, vocabulary, read))
    }

    /**
     * A portion as the walk of the works' values left it: its works [ids] and, of a facet after the first in the chain,
     * the chances of the facets before it made of them, packed ([before]).
     */
    class CountedPortion(val ids: List<Long>, val before: ChancesBefore?)

    /**
     * What the walk of the works' values came to: what they tell of the value side ([count]), and its [portions],
     * handed over once to the walk that makes their tasks ([prepared]), each let go as it is taken.
     */
    class Counted(val count: ValueCount, val portions: ArrayDeque<CountedPortion>) {
        /** The bytes the chances of the facets before this one are kept in ([ChancesBefore]) as the walk left them. */
        val keptBefore: Long = portions.sumOf { it.before?.bytes?.toLong() ?: 0L }
    }

    /**
     * THE WALK OF THE WORKS' VALUES ALONE: what the works [only] tell of the value side of the facet ([ValueCount]),
     * and its portions with the chances of the facets before this one made of them ([Counted]).
     */
    fun counted(only: Collection<Long>): Counted {
        val count = ValueCount(facet.key)
        val portions = ArrayDeque<CountedPortion>()
        forEach(inputs = false, only = only) { p ->
            val told =
                DatabaseRefused.during(FacetChain.computation(store, facet)) {
                    FacetData.count(store, facet, encoder, p.read, p.made, p.vocabulary, p.lines)
                }
            count.add(p.read, told, p.vocabulary, p.lines?.asked?.reader?.id)
            portions += CountedPortion(p.read.ids, if (k > 0) ChancesBefore.packed(store, p.read.ids, p.made) else null)
        }
        return Counted(count, portions)
    }

    /**
     * THE TASK OF EVERY PORTION OF THE WALK OF THE WORKS' VALUES [counted] MADE ONCE, of the value [side]: each read
     * again without the inputs of its works — of a facet that reads the site's line of characters with them, its way of
     * the line reads them ([InputsTaken]) —, the chances of the facets before this one those the walk made; the
     * portions taken of [counted] and let go one by one.
     */
    fun prepared(counted: Counted, side: ValueSide): List<FittingPortion> {
        val inputs = reading.chain.casts.reads(store, facet)
        val out = ArrayList<FittingPortion>(counted.portions.size)
        while (counted.portions.isNotEmpty()) {
            val c = counted.portions.removeFirst()
            checkpoint()
            reading.passes.worksRead(store, encoder, c.ids, characters, inputs = inputs).use { read ->
                val made =
                    c.before?.unpacked(store)?.also { reading.chain.readAbove(store, read, it, k) }
                        ?: reading.chain.before(store, encoder, read, k)
                out += FittingPortion.of(data(portionOf(read, made), side), facet.key, made)
            }
        }
        return out
    }

    /**
     * The task of the [portion] made once with the inputs of its works read anew, put on the card and freed once
     * [action] is done with it.
     */
    fun <T> withInputs(portion: FittingPortion, action: (FacetData) -> T): T {
        checkpoint()
        return reading.passes.inputsOf(store, encoder, portion.data.ids).use { action(portion.data.withInputs(it)) }
    }

    /**
     * The value side of the facet ([ValueSide]) of what the walk over every work [counted], of the dictionary's value
     * side and of every answer of the source ([answers]).
     */
    fun side(counted: ValueCount, answers: List<FacetCorrection>): ValueSide {
        val vocabulary = once.type.valueSide(store, facet, counted)
        return ValueSide.of(
            store,
            facet,
            encoder,
            counted,
            vocabulary,
            answers,
            store.wholeLinks(once.type.reads)[facet.key],
        )
    }

    /** The task of the portion [p] of the value [side], made with the database refused. */
    fun data(p: Portion, side: ValueSide): FacetData =
        DatabaseRefused.during(FacetChain.computation(store, facet)) {
            FacetData.load(
                store,
                facet,
                encoder,
                p.read,
                p.made,
                p.vocabulary,
                side = side,
                cast = p.lines,
            )
        }
}

/** What a pass over a facet reads its portions with ([FacetPass]). */
internal class FacetReading(
    val passes: WorkPasses,
    val chain: FacetChain,
    val vocabularies: FacetVocabularies,
)
