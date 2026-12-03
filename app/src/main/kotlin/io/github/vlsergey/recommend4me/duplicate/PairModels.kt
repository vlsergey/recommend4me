package io.github.vlsergey.recommend4me.duplicate

import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.scorer.Scorer
import io.github.vlsergey.recommend4me.settings.Settings
import io.github.vlsergey.recommend4me.source.TypeStore
import org.springframework.stereotype.Component
import tools.jackson.databind.json.JsonMapper

/**
 * THE CHANCES OF A PAIR by the models of the user's answers, as kept: the models the plugin of pairs leads its search
 * of the works by — that a pair is one work ([same]: the model before any answer when none is fitted), that it is one
 * series ([series]: none before any answer that a pair is one); [learnt]: the model of one work is of the user's
 * answers — and the scorer's models the chances are told by ([told]: owner, 2026-11-30, the pairs told by the same
 * models as the grades and interest), the plugin's own while there is none of a kind.
 */
class PairChances(
    val same: FittedPairModel,
    val series: FittedPairModel?,
    val learnt: Boolean,
    private val told: ToldPairs = ToldPairs(null, null),
) {
    /** The chances of the pairs whose features the [laid] layout makes: the models laid out for it once. */
    fun laid(laid: WorkLayout) = LaidChances(laid, same.scorer(laid.layout), series?.scorer(laid.layout), told)

    /** The chances of the [pairs], of the layout of their own facets and sites. */
    fun of(pairs: Collection<DuplicateCandidate>) = laid(WorkPairs.layoutOf(pairs.map { it.layers }))

    fun same(c: DuplicateCandidate): Double = of(listOf(c)).same(c.layers)

    fun series(c: DuplicateCandidate): Double? = of(listOf(c)).series(c.layers)
}

/** The scorer's models of the pairs of works as kept: of one work ([same]) and of one series ([series]). */
class ToldPairs(val same: ScoredPairs?, val series: ScoredPairs?)

/**
 * The chances of pairs of works by the models laid out for their layout ([PairChances.laid]): of a kind the scorer's
 * model told, by it; else by the plugin's that leads the search.
 */
class LaidChances(
    private val laid: WorkLayout,
    private val same: PairScorer,
    private val series: PairScorer?,
    private val told: ToldPairs,
) {
    fun same(layers: PairLayers): Double = both(listOf(layers)).first[0]

    fun series(layers: PairLayers): Double? = both(listOf(layers)).second?.get(0)

    /**
     * The chances of the pairs of the [layers], in their order — of one work, and of one series none before a pair is
     * said one —, their features made once and scored together.
     */
    fun both(layers: List<PairLayers>): Pair<DoubleArray, DoubleArray?> {
        val features = layers.map(laid::features)
        val ofSame =
            told.same?.chances(laid.layout, features) ?: DoubleArray(features.size) { same.chance(features[it]) }
        val ofSeries =
            told.series?.chances(laid.layout, features)
                ?: series?.let { s -> DoubleArray(features.size) { s.chance(features[it]) } }
        return ofSame to ofSeries
    }
}

/**
 * THE MODELS OF THE PAIRS: the plugin's ([PairModel]) its search of the works is led by, one a kind — one work, one
 * series of works — fitted the same way on the user's answers; and the scorers' the chances of the pairs are told by,
 * of the works and of the authors, one chosen for each search ([workScorer], [authorScorer]); kept with the searches
 * and read back by what made them.
 */
@Component
class PairModels(private val plugins: Plugins, private val settings: Settings, private val json: JsonMapper) {

    /**
     * The plugin of pairs a content type's pairs are looked for by: the one named by the setting
     * `duplicates.model.<type>`, else the first; null when none is installed — no pair is looked for then.
     */
    fun model(typeId: String): PairModel? =
        plugins.pairModels.firstOrNull { it.id == settings.get(setting(typeId)) } ?: plugins.pairModels.firstOrNull()

    /**
     * The scorer the chances of a content type's pairs of works are told by: the one named by the setting
     * `duplicates.scorer.<type>`, else the first; none when none is installed.
     */
    fun workScorer(typeId: String): Scorer? = scorer(workSetting(typeId))

    /**
     * The scorer the chances of a content type's pairs of authors are told by — of the same scorers as the works', the
     * authors giving their own features —: the one named by the setting `authors.duplicates.scorer.<type>`, else the
     * first; none when none is installed.
     */
    fun authorScorer(typeId: String): Scorer? = scorer(authorSetting(typeId))

    /** The scorer [id] made the one of the type's pairs of works; false of no such scorer. */
    fun chooseWorkScorer(typeId: String, id: String): Boolean = choose(workSetting(typeId), id)

    /** The scorer [id] made the one of the type's pairs of authors; false of no such scorer. */
    fun chooseAuthorScorer(typeId: String, id: String): Boolean = choose(authorSetting(typeId), id)

    /** Every scorer installed, by its id: the ways the chances of the pairs may be told. */
    fun scorerIds(): List<String> = plugins.scorers.map { it.id }

    /** The scorer's model of pairs kept as [bytes], read by the scorer [id] that made it; none of one gone. */
    fun unpack(id: String, bytes: ByteArray): ScoredPairs? =
        plugins.scorers.firstOrNull { it.id == id }?.let { ScoredPairs.unpack(it, bytes, json) }

    /** The model [told] as kept. */
    fun pack(told: ScoredPairs): ByteArray = told.pack(json)

    private fun scorer(setting: String): Scorer? =
        plugins.scorers.firstOrNull { it.id == settings.get(setting) } ?: plugins.scorers.firstOrNull()

    private fun choose(setting: String, id: String): Boolean {
        if (plugins.scorers.none { it.id == id }) return false
        settings.set(setting, id)
        return true
    }

    /**
     * The models kept of the [type], unpacked by the plugin in use when it made them; else the model before any answer
     * of one work, and none of a series. Null without a plugin of pairs.
     */
    fun of(type: TypeStore): PairChances? {
        val model = model(type.id) ?: return null
        val kept = type.duplicates.search()
        val search = kept?.takeIf { it.model == model.id }
        val same = search?.same?.let(model::unpack)
        val told =
            kept?.toldScorer?.let { id ->
                ToldPairs(kept.toldSame?.let { unpack(id, it) }, kept.toldSeries?.let { unpack(id, it) })
            } ?: ToldPairs(null, null)
        return PairChances(same ?: model.prior(), search?.series?.let(model::unpack), same != null, told)
    }

    companion object {
        /** The setting the plugin of pairs of a content type is named by. */
        fun setting(typeId: String) = "duplicates.model.$typeId"

        /** The setting the scorer of the pairs of works of a content type is named by. */
        fun workSetting(typeId: String) = "duplicates.scorer.$typeId"

        /** The setting the scorer of the pairs of authors of a content type is named by. */
        fun authorSetting(typeId: String) = "authors.duplicates.scorer.$typeId"

        /**
         * The models of the user's answers on the [pairs] ([said]) fitted by the [model], of the pairs answered alone —
         * by the user or by the sites (user, 2026-11-18: "why do you learn of different works not marked as different?
         * the unmarked pairs come by themselves when you bring me pairs that are different and I mark them"): of one
         * work, a pair said one series a different one, the translations and the parts left out (user, 2026-10-30: a
         * translation's authors differ while its tags and description are the other's, a part is neither one nor two);
         * of one series, every answer but the series a pair not of one — but one work, left out: a pair of one work is
         * not said not to be of one series (user, 2026-11-18: "one work must not count as the answer 'no' to whether it
         * is one series"). None of a kind no pair was said to be of.
         */
        fun fit(
            model: PairModel,
            pairs: Collection<DuplicateCandidate>,
            said: Map<Pair<ItemKey, ItemKey>, DuplicateAnswer>,
        ): FittedPairs {
            val (same, series) = learning(pairs, said)
            return FittedPairs(
                model.fit(same.layout, same.pairs, same.said),
                model.fit(series.layout, series.pairs, series.said),
            )
        }

        /**
         * What the models of one work and of one series learn of ([fit]): of the [pairs] the user's answers [said] on,
         * of the layout of their facets and sites.
         */
        fun learning(
            pairs: Collection<DuplicateCandidate>,
            said: Map<Pair<ItemKey, ItemKey>, DuplicateAnswer>,
        ): Pair<PairLearning, PairLearning> {
            val answered = pairs.filter { it.pair in said }
            val ofSame = answered.filter {
                said.getValue(it.pair).let { a -> a != DuplicateAnswer.TRANSLATION && a != DuplicateAnswer.PARTIAL }
            }
            val ofSeries = answered.filter { said[it.pair] != DuplicateAnswer.SAME }
            val laid = WorkPairs.layoutOf(answered.map { it.layers })
            return PairLearning(
                laid.layout,
                ofSame.map { laid.features(it.layers) },
                ofSame.map { said.getValue(it.pair) == DuplicateAnswer.SAME },
            ) to
                PairLearning(
                    laid.layout,
                    ofSeries.map { laid.features(it.layers) },
                    ofSeries.map { said.getValue(it.pair) == DuplicateAnswer.SERIES },
                )
        }
    }
}

/** The models of the kinds of pairs a fitting made: none of a kind no pair was said to be of. */
class FittedPairs(val same: FittedPairModel?, val series: FittedPairModel?)
