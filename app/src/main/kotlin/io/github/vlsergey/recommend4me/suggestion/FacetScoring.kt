package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.database.DatabaseRefused
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(FacetScoring::class.java)

/**
 * A facet's model as a pass scores its works by it: the [suggester]'s [model] kept, of the value [side], and how its
 * chances are made true to the user's answers ([calibration]; null: the suggester's own).
 */
internal class PassModel(
    val suggester: FacetSuggester,
    val model: ByteArray,
    val side: ValueSide,
    val calibration: Calibration?,
)

/**
 * THE CUTOFF OF A CALIBRATED FACET'S MODEL MADE ANEW OF THE CHANCES OF THE WORKS RATED AND ANSWERED ON, A PORTION AT A
 * TIME ([FacetSuggester.scoring]), the database refused: every portion's chances put among those before the facet
 * ([FacetChain.before]), the chances of the values open to the model counted ([OpenChances]) and its cutoff kept anew
 * for the next pass — a part of the model. The values the model gives the works are not written here: they are filled
 * into the index of the list after the models are fitted, last of the queue (user, 2026-11-18). A facet of no
 * calibration is not walked.
 */
internal class FacetScoring {
    /** What a walk made, as its log tells it. */
    private class Told {
        var works = 0
        var given = 0L
        var wide = 0
        var most = 0
        var mostOf: Long? = null
    }

    /**
     * Every work of the [pass] scored by the [model], its cutoff made anew; nothing of a model of no calibration. The
     * works the model learnt of by the tasks of the [fitted] portions made for it, their preloaded inputs; the works
     * rated and not answered on read whole. Whether the cutoff moved.
     */
    fun walk(pass: FacetPass, model: PassModel?, fitted: List<FittingPortion>): Boolean {
        val facet = pass.facet
        val store = pass.store
        val calibration = model?.calibration ?: return false
        val started = System.currentTimeMillis()
        val open = OpenChances()
        val told = Told()
        val score =
            DatabaseRefused.during(FacetChain.computation(store, facet)) {
                model.suggester.prepareScoring(model.model)
            }
        fun scored(data: FacetData, made: MadeChances) {
            DatabaseRefused.during(FacetChain.computation(store, facet)) {
                score(data.task)?.use {
                    ShownChances.keep(made, facet, data, it, calibration = calibration)
                }
            }
            count(open, data, made, facet.key)
            tell(told, data.ids, made, facet.key)
        }
        // Of the works the user rated or answered on of the facet: the works the user looks at, not every one (owner,
        // 2026-11-19: no walk over every work of a source to make its models)
        pass.eachWithInputs(fitted) { portion, data -> scored(data, portion.drafted(facet.key)) }
        pass.forEach(inputs = true, only = pass.said.rated.filter { it !in pass.works }) { p ->
            scored(pass.data(p, model.side), p.made)
        }
        val moved = keepCutoff(pass, open, calibration)
        log.info(
            "{}: chances of {} of {} works made for its cutoff in {} ms; {} values given in all, {} works given more " +
                "than {}, the most {} to {}",
            store.id,
            facet.key,
            told.works,
            System.currentTimeMillis() - started,
            told.given,
            told.wide,
            MANY_GIVEN,
            told.most,
            told.mostOf,
        )
        return moved
    }

    /**
     * How many values the model gives the works [ids] of the [facet] by their chances [made]: a model that gives one
     * work dozens tells of itself.
     */
    private fun tell(told: Told, ids: List<Long>, made: MadeChances, facet: String) {
        ids.forEach { id ->
            val given = ModelValues.given(made[id]?.get(facet).orEmpty()).size
            told.works++
            told.given += given
            if (given > MANY_GIVEN) told.wide++
            if (given > told.most) {
                told.most = given
                told.mostOf = id
            }
        }
    }

    /**
     * The chances of the values of the works of [data] open to the model — neither the site gives a work, nor a draft,
     * nor the user answered on: the model's to give or not — counted into [open].
     */
    private fun count(open: OpenChances, data: FacetData, made: MadeChances, facet: String) {
        data.ids.forEachIndexed { i, id ->
            // The values the user answered on are the user's, not the model's to give
            val said = (data.saidYes.getOrNull(i) ?: IntArray(0)) + (data.saidNo.getOrNull(i) ?: IntArray(0))
            val answered = said.asList().mapNotNull { data.keyOf(it) }.toSet()
            made[id]?.get(facet)?.values?.forEach {
                if (!it.had && !it.drafted && it.key !in answered) open.add(it.chance)
            }
        }
    }

    /**
     * The facet's cutoff worked out anew of the chances [open] of every work of the pass ([OpenChances.balanced]), kept
     * for the next pass when it moved; whether it did.
     */
    private fun keepCutoff(pass: FacetPass, open: OpenChances, calibration: Calibration): Boolean {
        val threshold = open.balanced()
        if (threshold == calibration.threshold) return false
        pass.store.suggestions.keepCalibration(pass.facet.key, calibration.withThreshold(threshold))
        log.info(
            "{}: the cutoff of {} of {} values open moved from {} to {}",
            pass.store.id,
            pass.facet.key,
            open.size,
            "%.3f".format(calibration.threshold),
            "%.3f".format(threshold),
        )
        return true
    }

    private companion object {
        /**
         * How many values given to one work the log of a pass counts the works above: a sign of a model gone wide, not
         * a rule.
         */
        const val MANY_GIVEN = 10
    }
}
