package io.github.vlsergey.recommend4me.duplicate

import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.settings.Settings
import io.github.vlsergey.recommend4me.source.TypeStore
import org.springframework.stereotype.Component

/**
 * THE CHANCES OF A PAIR by the models of the user's answers, as kept: that it is one work ([same] — the model before
 * any answer when none is fitted) and that it is one series of works ([series] — none before any answer that a pair is
 * one). [learnt]: the model of one work is of the user's answers.
 */
class PairChances(val same: FittedPairModel, val series: FittedPairModel?, val learnt: Boolean) {
    /** The chances of the pairs whose features the [laid] layout makes: the models laid out for it once. */
    fun laid(laid: WorkLayout) = LaidChances(laid, same.scorer(laid.layout), series?.scorer(laid.layout))

    /** The chances of the [pairs], of the layout of their own facets and sites. */
    fun of(pairs: Collection<DuplicateCandidate>) = laid(WorkPairs.layoutOf(pairs.map { it.layers }))

    fun same(c: DuplicateCandidate): Double = of(listOf(c)).same(c.layers)

    fun series(c: DuplicateCandidate): Double? = of(listOf(c)).series(c.layers)
}

/** The chances of pairs of works by the models laid out for their layout ([PairChances.laid]). */
class LaidChances(private val laid: WorkLayout, private val same: PairScorer, private val series: PairScorer?) {
    fun same(layers: PairLayers): Double = same.chance(laid.features(layers))

    fun series(layers: PairLayers): Double? = series?.chance(laid.features(layers))
}

/**
 * THE MODELS OF THE PAIRS, a plugin's ([PairModel]): one a kind — one work, one series of works — fitted the same way
 * on the user's answers, kept with the search ([DuplicateSearch]) and read back by the plugin that made them.
 */
@Component
class PairModels(private val plugins: Plugins, private val settings: Settings) {

    /**
     * The plugin of pairs a content type's pairs are looked for and compared by: the one named by the setting
     * `duplicates.model.<type>`, else the first; null when none is installed — no pair is looked for then.
     */
    fun model(typeId: String): PairModel? =
        plugins.pairModels.firstOrNull { it.id == settings.get(setting(typeId)) } ?: plugins.pairModels.firstOrNull()

    /** The plugin of pairs [id] made the one of the type; false of no such plugin. */
    fun choose(typeId: String, id: String): Boolean {
        if (plugins.pairModels.none { it.id == id }) return false
        settings.set(setting(typeId), id)
        return true
    }

    /**
     * The plugin of pairs a content type's authors' pairs are compared by — one of the plugins the works' pairs are,
     * the authors giving their own features (owner, 2026-11-30) —: the one named by the setting
     * `authors.duplicates.model.<type>`, else the first; null when none is installed.
     */
    fun authorModel(typeId: String): PairModel? =
        plugins.pairModels.firstOrNull { it.id == settings.get(authorSetting(typeId)) }
            ?: plugins.pairModels.firstOrNull()

    /** The plugin of pairs [id] made the one of the type's authors' pairs; false of no such plugin. */
    fun chooseAuthorModel(typeId: String, id: String): Boolean {
        if (plugins.pairModels.none { it.id == id }) return false
        settings.set(authorSetting(typeId), id)
        return true
    }

    /** Every plugin of pairs installed, by its id. */
    fun ids(): List<String> = plugins.pairModels.map { it.id }

    /**
     * The models kept of the [type], unpacked by the plugin in use when it made them; else the model before any answer
     * of one work, and none of a series. Null without a plugin of pairs.
     */
    fun of(type: TypeStore): PairChances? {
        val model = model(type.id) ?: return null
        val search = type.duplicates.search()?.takeIf { it.model == model.id }
        val same = search?.same?.let(model::unpack)
        return PairChances(same ?: model.prior(), search?.series?.let(model::unpack), same != null)
    }

    companion object {
        /** The setting the plugin of pairs of a content type is named by. */
        fun setting(typeId: String) = "duplicates.model.$typeId"

        /** The setting the plugin of pairs of a content type's authors is named by. */
        fun authorSetting(typeId: String) = "authors.duplicates.model.$typeId"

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
