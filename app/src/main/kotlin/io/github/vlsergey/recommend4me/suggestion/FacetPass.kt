package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.background.Background
import io.github.vlsergey.recommend4me.cast.SaidLines
import io.github.vlsergey.recommend4me.correction.FacetCorrection
import io.github.vlsergey.recommend4me.database.DatabaseRefused
import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.encoder.TextEncoder
import io.github.vlsergey.recommend4me.item.EveryItemFacets
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.SourceStore
import java.util.concurrent.atomic.AtomicReference
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(FacetPass::class.java)

/**
 * ONE FACET OF A PASS OVER EVERY WORK OF A SOURCE, THE [k]-TH OF ITS CHAIN, A PORTION AT A TIME (user, 2026-11-17: no
 * pass holds more than [TaskPortions.MOST] works). The walk of the works' values ([counted]) reads every portion of the
 * database — its works ([WorksRead]), the dictionary's word on the values each work may have
 * ([FacetVocabularies.vocabularyOf]), the works' lines — and the values the models of the facets before this one give
 * its works ([FacetChain.before]), what the value side is made of ([side]); it hands its numbered portions
 * ([PortionCount]) to the walk that translates them to the common columns ([prepared]); every walk after — as many as
 * its suggester's fitting needs ([FacetPortions]), the one of its chances ([FacetScoring]) — goes over those tasks, the
 * inputs of their works read anew ([eachWithInputs]) (owner, 2026-12-12).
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
    private val models = FacetChain.Models()
    private val bases = WorkBases(facet.key, store.schema.facets.map { it.key })

    /**
     * Of a facet learnt from the sites' tags, the tags of a universe ([TagVocabulary]): which they are read whole once,
     * on the thread of the work, and every portion read side by side reads them by their keys — what reads whole is the
     * work's thread's alone ([io.github.vlsergey.recommend4me.database.WholeReads]).
     */
    private val tagsOfUniverses: Which<Long> =
        Which.of(
            if (facet.examplesFrom == null) emptyList()
            else store.tags.sorts.universesOf(Which.every(once.type.reads)).keys
        )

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
            val withInputs = inputs || k > 0
            reading.passes
                .worksRead(
                    store,
                    encoder,
                    ids,
                    characters,
                    card = withInputs,
                    inputs = withInputs,
                    known = readFacets(ids),
                )
                .use { read ->
                    action(portionOf(read, reading.chain.before(store, encoder, read, k, models)))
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
                tagsOfUniverses,
                site = read.site,
            )
        return Portion(read, made, vocabulary, reading.chain.linesOf(store, facet, vocabulary, read))
    }

    /** Each portion is consumed once as its rows are translated to the common columns. */
    class Counted(val count: ValueCount, val portions: ArrayDeque<PortionCount>)

    /**
     * THE WALK OF THE WORKS' VALUES ALONE: what the works [only] tell of the value side of the facet ([ValueCount]),
     * and its portions with the chances of the facets before this one made of them ([Counted]).
     */
    fun counted(only: Collection<Long>): Counted {
        val count = ValueCount()
        val portions = ArrayDeque<PortionCount>()
        val progress = LoggedProgress(log, "${store.id}: works counted for ${facet.key}", only.size.toLong())
        val windows = reading.passes.portionsOf(only).chunked(SIDE_BY_SIDE)
        var ready = emptyList<EveryItemFacets>()
        // The same reader fills the first window here and each following one alongside the workers.
        val readers = windows.map { window ->
            {
                ready = window.map { ids -> readFacets(ids) }
                null
            }
        }
        readers.firstOrNull()?.invoke()
        windows.forEachIndexed { at, window ->
            val current = ready
            val tasks = ArrayList<() -> PortionTold?>()
            window.forEachIndexed { i, ids -> tasks += { countedOf(ids, current[i]) } }
            readers.getOrNull(at + 1)?.let { tasks += it }
            reading.background.sideBySide(NAME, SIDE_BY_SIDE + 1, tasks).filterNotNull().forEach { c ->
                count.add(c.ids, c.told, c.vocabulary, c.castReader, c.rows)
                portions += c.told
                progress.advance(c.ids.size.toLong())
            }
        }
        progress.endedIfLong()
        return Counted(count, portions)
    }

    /** One reader of the source's item rows, in key order. No card buffers are held by the read ahead. */
    private fun readFacets(ids: List<Long>): EveryItemFacets {
        checkpoint()
        val start = System.nanoTime()
        val site = store.items.facetsOf(ids)
        val read = System.nanoTime()
        val answers = said.answers.portion(ids)
        if (ids.size >= LOGGED_WORKS) {
            log.info(
                "{}: of {} works read ahead site {} ms, answers from snapshot {} ms",
                store.id,
                ids.size,
                (read - start) / NANOS_PER_MS,
                (System.nanoTime() - read) / NANOS_PER_MS,
            )
        }
        return EveryItemFacets(site, answers.byItem, answers.complete)
    }

    /**
     * What a portion of the walk of the works' values tells — of its works [read], of the dictionary's [vocabulary] and
     * the way of the site's line [castReader] — of the value side ([told]), counted in the order of the portions.
     */
    private class PortionTold(
        val ids: List<Long>,
        val told: PortionCount,
        val vocabulary: Vocabulary?,
        val castReader: String?,
        val rows: Array<WorkBases.Row>,
    )

    /**
     * The portion of the works [ids] of the walk of the works' values read and told of: its values alone, but of a
     * facet after the first in the chain, whose context the facets before it make of the works' inputs, put on the card
     * and freed once told.
     */
    private fun countedOf(ids: List<Long>, known: EveryItemFacets): PortionTold {
        checkpoint()
        val inputs = k > 0 || reading.chain.casts.reads(store, facet)
        return reading.passes
            .worksRead(store, encoder, ids, characters, card = inputs, inputs = inputs, known = known)
            .use { read ->
                val p = portionOf(read, reading.chain.before(store, encoder, read, k, models))
                val told =
                    DatabaseRefused.during(FacetChain.computation(store, facet)) {
                        FacetData.count(store, facet, encoder, read, p.made, p.vocabulary, p.lines)
                    }
                // Finish the work's fingerprints here so the merger need not retain this WorksRead.
                PortionTold(
                    read.ids,
                    told,
                    p.vocabulary,
                    p.lines?.asked?.reader?.id,
                    bases.of(store, encoder, read),
                )
            }
    }

    /** Materialize the common columns once. Nothing from the database is needed at this point. */
    fun prepared(counted: Counted, side: ValueSide): List<FittingPortion> {
        val out = ArrayList<FittingPortion>(counted.portions.size)
        while (counted.portions.isNotEmpty()) {
            checkpoint()
            val window = List(minOf(SIDE_BY_SIDE, counted.portions.size)) { counted.portions.removeFirst() }
            val made = window.map { c ->
                {
                    DatabaseRefused.during(FacetChain.computation(store, facet)) {
                        c.prepare(store, facet, side)
                    }
                }
            }
            out += reading.background.sideBySide(NAME, SIDE_BY_SIDE, made)
        }
        return out
    }

    /**
     * The task of every portion of [portions] made once, with the inputs of its works read anew, handed to [action] in
     * their order: the inputs of the next portion read and put on the card while [action] works on this one, side by
     * side (owner, 2026-12-12: "prefetch the next portion's inputs") — the disk's work under the card's and the
     * processor's —, and those of each freed once [action] is done with it.
     */
    fun eachWithInputs(portions: List<FittingPortion>, action: (FittingPortion, FacetData) -> Unit) {
        if (portions.isEmpty()) return
        checkpoint()
        var inputs = inputsOf(portions.first())
        portions.forEachIndexed { i, portion ->
            checkpoint()
            val next = portions.getOrNull(i + 1)
            val ahead = AtomicReference<WorkInputs?>()
            var done = false
            try {
                reading.background.sideBySide(
                    AHEAD,
                    2,
                    listOf({ action(portion, portion.data.withInputs(inputs)) }, { ahead.set(next?.let(::inputsOf)) }),
                )
                done = true
            } finally {
                inputs.close()
                // Failed: what was read ahead goes with this portion's
                if (!done) ahead.get()?.close()
            }
            ahead.get()?.let { inputs = it }
        }
    }

    /** The inputs of the works of the [portion] read and put on the card. */
    private fun inputsOf(portion: FittingPortion): WorkInputs =
        reading.passes.inputsOf(store, encoder, portion.data.ids)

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

/**
 * What a pass over a facet reads its portions with ([FacetPass]), and where it reads and makes them side by side
 * ([background]).
 */
internal class FacetReading(
    val passes: WorkPasses,
    val chain: FacetChain,
    val vocabularies: FacetVocabularies,
    val background: Background,
)

/**
 * How many portions of a walk are read and made side by side, each on a thread of its own, within the one work of the
 * queue that fits the model (owner, 2026-12-12: "parallel counting of 2-3 portions, still one work of fitting the
 * model"): a portion's computation is a thread's, its reading of the database the disk's, the cores many — of ficbook's
 * languages the walk of the works' values was 2.5 s a portion, four fifths of it the computation of the chain.
 */
private const val SIDE_BY_SIDE = 3
private const val LOGGED_WORKS = 1000
private const val NANOS_PER_MS = 1_000_000L

/** The name of the threads the portions are made side by side on. */
private const val NAME = "facet-portions"

/** The name of the threads a walk over the tasks made reads the inputs of the next portion on. */
private const val AHEAD = "facet-inputs-ahead"
