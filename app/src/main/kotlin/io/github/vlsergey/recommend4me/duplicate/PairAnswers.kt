package io.github.vlsergey.recommend4me.duplicate

import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.series.NormalizedSeriesRepository
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.work.Works
import org.springframework.stereotype.Component

/**
 * The user's word on a pair: one work; different works; or related works ([related]) — one the TRANSLATION of the
 * other, one a PARTIAL of the other (both finished, one holding a part of the other's text: a volume, a collection the
 * other is in), two works of one SERIES (the volumes of a cycle) — not linked, each its own grade and interest. A copy
 * a site has not all the chapters of, one of the two still being written, is one work (owner, 2026-12-03). A part is of
 * one cycle with the whole ([oneSeries]; owner, 2026-12-03: "a part is to be counted one cycle"). A translation and a
 * part are left out of the model of one work ([PairModels.fit]): a translation's authors differ while its tags and
 * description are the other's — neither one work nor two; two works of one series are two works, and what the model of
 * a series learns from.
 */
enum class DuplicateAnswer {
    SAME,
    DIFFERENT,
    TRANSLATION,
    PARTIAL,
    SERIES;

    /**
     * Related works, kept by their kind ([io.github.vlsergey.recommend4me.correction.TypeLinkRepository.relate]): not
     * linked.
     */
    val related: Boolean
        get() = this == TRANSLATION || this == PARTIAL || this == SERIES

    /** Two works of one cycle: of one series, or one a part of the other. */
    val oneSeries: Boolean
        get() = this == SERIES || this == PARTIAL
}

/**
 * The user's word on every pair, the smaller key first ([words]), and of them the pairs of one normalized series the
 * user did not say so of ([derived], [NormalizedSeriesRepository]) — by the series of the sites, or a work of the
 * series another said to be one series: weighing as one said, told apart only to be shown so. A word "different" on two
 * works of one series is not heeded: the pair is of the series
 * ([io.github.vlsergey.recommend4me.series.SeriesDifferences]).
 */
class Said(private val words: Map<Pair<ItemKey, ItemKey>, DuplicateAnswer>, val derived: Set<Pair<ItemKey, ItemKey>>) :
    Map<Pair<ItemKey, ItemKey>, DuplicateAnswer> by words

/**
 * THE USER'S WORD ON EVERY PAIR of works across the sites of a type, read anew at every asking: a word is on the two
 * normalized works, of every pair of their items alike; two works of one normalized series are of one series as if said
 * so.
 */
@Component
class PairAnswers(private val works: Works) {

    /**
     * The user's word on every pair across the sites, the smaller key first: one work (linked, by any way), different,
     * related — one series of every two works of a normalized series too.
     */
    fun said(reads: WholeReads, type: TypeStore): Said {
        val out = HashMap<Pair<ItemKey, ItemKey>, DuplicateAnswer>()
        type.links.distincts().forEach { out[it] = DuplicateAnswer.DIFFERENT }
        type.links.relations().forEach { (pair, kind) ->
            runCatching { DuplicateAnswer.valueOf(kind) }.getOrNull()?.takeIf { it.related }?.let { out[pair] = it }
        }
        val derived = ofSeries(type, out)
        derived.forEach { out[it] = DuplicateAnswer.SERIES }
        works.of(reads, type).linkedWorks().forEach { members ->
            members.forEachIndexed { k, a ->
                // Of one site too: the pairs are looked for on every site, its own among them
                members.drop(k + 1).forEach { b -> out[type.links.ordered(a, b)] = DuplicateAnswer.SAME }
            }
        }
        return Said(out, derived)
    }

    /**
     * The user's word on each of the [pairs] of items, the smaller key first, as [said] tells it of every pair — one
     * work, different, related, one series of the two works of a normalized series —: by the keys of the pairs, their
     * works and their series alone. A pair of no word is left out.
     */
    fun saidOf(
        type: TypeStore,
        pairs: Collection<Pair<ItemKey, ItemKey>>,
    ): Map<Pair<ItemKey, ItemKey>, DuplicateAnswer> {
        val ordered = pairs.map { (a, b) -> type.links.ordered(a, b) }.distinct()
        val words = type.links.words(ordered)
        val keys = ordered.flatMap { it.toList() }.distinct()
        val workOf = type.works.worksOf(keys)
        val seriesOf = type.series.ofWorks(workOf.values)
        return ordered
            .mapNotNull { pair ->
                val said = words[pair]?.let { runCatching { DuplicateAnswer.valueOf(it) }.getOrNull() }
                val x = workOf[pair.first]?.let(seriesOf::get)
                val oneSeries = x != null && x == workOf[pair.second]?.let(seriesOf::get)
                // A word "different" on two works of one series not heeded: the series is stronger
                val answer =
                    if (oneSeries && (said == null || said == DuplicateAnswer.DIFFERENT)) DuplicateAnswer.SERIES
                    else said
                answer?.let { pair to it }
            }
            .toMap()
    }

    /**
     * Of every two works of a normalized series, every pair of their items the user said nothing of — or "different" of
     * — in [out]: one series by the series.
     */
    private fun ofSeries(
        type: TypeStore,
        out: Map<Pair<ItemKey, ItemKey>, DuplicateAnswer>,
    ): Set<Pair<ItemKey, ItemKey>> {
        val derived = HashSet<Pair<ItemKey, ItemKey>>()
        // The series streamed, the items of their works read a portion of series at a time
        val portion = ArrayList<List<Long>>()
        fun pairsOf() {
            val items = type.works.itemsOf(portion.flatten())
            portion.forEach { works ->
                works.forEachIndexed { k, x ->
                    works.drop(k + 1).forEach { y ->
                        for (i in items[x].orEmpty()) for (j in items[y].orEmpty()) {
                            val pair = type.links.ordered(i, j)
                            // A word "different" on two works of one series not heeded: the series is stronger, and
                            // the word is taken back as their works change (SeriesDifferences)
                            if (pair !in out || out[pair] == DuplicateAnswer.DIFFERENT) derived += pair
                        }
                    }
                }
            }
            portion.clear()
        }
        type.series.forEachSeries { _, works ->
            portion += works
            if (portion.sumOf { it.size } >= PORTION) pairsOf()
        }
        pairsOf()
        return derived
    }
}

/** The works whose items one reading of the pairs of the series asks for: the length of a query, not a meaning. */
private const val PORTION = 5_000
