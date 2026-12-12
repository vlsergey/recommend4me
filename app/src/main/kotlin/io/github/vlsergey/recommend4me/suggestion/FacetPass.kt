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
 * pass holds more than [TaskPortions.MOST] works): every walk over the works reads every portion anew of the database
 * ([forEach]) — its works ([WorksRead]), the dictionary's word on the values each work may have
 * ([FacetVocabularies.vocabularyOf]), the works' lines — and lets it go before the next; the values the models of the
 * facets before this one give its works made the first time a portion is walked ([FacetChain.before]) and kept packed
 * for the walks after ([ChancesBefore]). The walks of a facet: one of the works' values alone, of what the value side
 * is made of ([counted], [side]); as many as its suggester's fitting needs ([FacetPortions]); one of its chances made
 * and kept ([FacetScoring]).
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
     * Every portion of the works [only] in turn, in the order of their ids — the works the model learns of, never every
     * one; [inputs]: their vectors read and put on the card, freed once [action] is done with the portion — false:
     * their values alone, but of a facet after the first in the chain, whose context the facets before it make of the
     * works' inputs ([FacetChain.before]).
     */
    fun forEach(inputs: Boolean, only: Collection<Long>, action: (Portion) -> Unit) =
        reading.passes.forEachPortion(only) { ids -> read(ids, inputs, action) }

    /**
     * The chances of the facets before this one in the chain, made of a portion the first time it is walked and kept
     * for the walks after ([ChancesBefore]).
     */
    private val before = ChancesBefore(store)

    /** The bytes the chances of the facets before this one are kept in ([ChancesBefore]), as the pass is now. */
    val keptBefore: Long
        get() = before.bytes

    /**
     * The portion of the works [ids], read and handed to [action]: the chances of the facets before this one made of
     * the works' inputs the first time it is read, kept of it after ([ChancesBefore]).
     */
    private fun read(ids: List<Long>, inputs: Boolean, action: (Portion) -> Unit) {
        checkpoint()
        val kept = k > 0 && before.has(ids)
        val withInputs = inputs || (k > 0 && !kept)
        val passes = reading.passes
        passes.worksRead(store, encoder, ids, characters, card = withInputs, inputs = withInputs).use { read ->
            val made =
                if (kept) before.of(ids).also { reading.chain.readAbove(store, read, it, k) }
                else reading.chain.before(store, encoder, read, k).also { if (k > 0) before.keep(ids, it) }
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
            action(Portion(read, made, vocabulary, reading.chain.linesOf(store, facet, vocabulary, read)))
        }
    }

    /**
     * THE WALK OF THE WORKS' VALUES ALONE: what the works [only] tell of the value side of the facet ([ValueCount]).
     */
    fun counted(only: Collection<Long>): ValueCount {
        val count = ValueCount(facet.key)
        forEach(inputs = false, only = only) { p ->
            val told =
                DatabaseRefused.during(FacetChain.computation(store, facet)) {
                    FacetData.count(store, facet, encoder, p.read, p.made, p.vocabulary, p.lines)
                }
            count.add(p.read, told, p.vocabulary, p.lines?.asked?.reader?.id)
        }
        return count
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
