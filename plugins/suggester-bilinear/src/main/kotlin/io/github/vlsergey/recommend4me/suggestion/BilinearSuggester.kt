package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.matrix.Cublas
import io.github.vlsergey.recommend4me.onnx.Onnx

/**
 * THE VALUES OF A FACET BY ONE MODEL ([Bilinear]) of every item and every value — the tags, the universes, the
 * characters, the pairings alike: every input of the item the model of the grades reads, the item's other facets, the
 * value's name and groups, the pair's own features.
 *
 * LEARNT A PORTION OF THE ITEMS AT A TIME ([TaskPortions]): no fitting holds more than a portion's items, of a source
 * of a million works (user, 2026-11-17). A walk over the portions reads every work anew, so a fitting walks them a few
 * times ([PortionFitting]): from scratch once to see them ([Survey]), a few times to descend ([Descent]: every model's
 * points moved by the gradient of a portion at a time, [Plan]), and once to score them by the model kept
 * ([ScoredPortions]). A facet of no more works than a portion holds is fitted over them whole instead: every model's
 * minimum searched by L-BFGS ([WholeSearch]) — of author.today's tags a held-out loss of 0.0007 where the descent held
 * 0.002 at its best, in a tenth of the time (2026-11-19).
 *
 * EVERY ITEM IS JUDGED BY A MODEL THAT DID NOT LEARN FROM IT. The items fall into [FOLDS] folds by their ids; a model
 * is fitted on the items of all folds but one, and judges the items of that one. What a work's labels say of it does
 * not vouch for itself: an answer on a work does not move its own chances — the next likeliest are offered after it.
 * The scores the folds of the chosen setting give the values the user answered on are handed over with the fitting
 * ([FittedSuggester.heldOut]): what the application calibrates the chances by.
 *
 * NO NUMBER OF THE MODEL IS CHOSEN BY HAND: the penalties — on the weights the values share and on every value's own,
 * apart ([Penalty]) — are chosen by the held-out loss of every fold summed, the strongest within one standard error of
 * the least, every penalty's every fold descending together, in the same walks; past the edge of those tried while the
 * held-out loss still falls there ([PenaltyChoice]).
 *
 * ONE VERSION (owner, 2026-11-19: "merge bilinear into one version"): "bilinear-2", the one that searched a portion's
 * works whole beside "bilinear-1", which descended them as any other.
 *
 * A REFIT OF MORE ITEMS THAN A PORTION HOLDS GOES ON FROM THE STATE FITTED LAST: its weights carried to the facet as it
 * is now, by the keys of the features and the values, its layout's scales kept, and the penalty chosen again beside the
 * last one — three walks where a fitting from scratch takes five to eight. From scratch only the first time, or when
 * the last state does not read the facet.
 *
 * A FACET SEARCHED WHOLE IS FITTED FROM SCRATCH AT EVERY REFIT: its search goes to its minimum (user, 2026-12-07: "a
 * refit goes to convergence"), and the same answers make the same model. Gone on from the last state, it did not: the
 * model is of two sides multiplied, of many minima, and the one reached is the one nearest the start — of 60 works of
 * the characters of the tests, the penalty walked down to 1e-7 where the loss is all but flat, and three refits on the
 * same answers moved a character's chance from 0.12 to 0.06. Its start and its penalties are then of the data alone.
 */
class BilinearSuggester
internal constructor(
    /** The runtime whose libraries of the card the products go through, when there is one: on the processor without. */
    private val onnx: Onnx?
) : FacetSuggester {
    constructor() : this(null)

    override val id = "bilinear-2"

    override fun fit(portions: TaskPortions, previous: FittedSuggester?, stop: () -> Boolean): FittedSuggester? {
        if (portions.values.valueCount == 0 || portions.items == 0) return null
        // GONE ON FROM THE STATE FITTED LAST, of more items than a portion holds: a few answers or works more move the
        // optimum a little, and the walk to it from the last is short. Of fewer, from scratch: the same answers, the
        // same model
        val last =
            (previous as? FittedBilinear)?.takeIf {
                it.folds.size == FOLDS && it.rank == RANK && portions.items > portions.most
            }
        return PortionFitting(portions, last, onnx?.cudaLibraries()?.let(Cublas::open), stop).fitted()
    }

    override fun unpack(bytes: ByteArray, task: SuggestionTask): FittedSuggester? =
        FittedBilinear.read(bytes, task, FOLDS)

    /** A work is scored of its own features by the coordinates of the values kept: no other work read. */
    override fun scoring(model: ByteArray, task: SuggestionTask): SuggestionScores? = prepareScoring(model)(task)

    override fun prepareScoring(model: ByteArray): (SuggestionTask) -> SuggestionScores? {
        val scoring = Scoring.read(model)
        return { task -> scoring?.of(task)?.takeIf { it.design.readsItems(task) }?.on(task) }
    }

    /**
     * Every value's share of the works the model was fitted on, kept with the scoring; none of a scoring kept before it
     * was — till the next fitting.
     */
    override fun weights(model: ByteArray): DoubleArray? = Scoring.read(model)?.weights()

    companion object {
        /** The folds an item is held out in: four fifths of the items teach the model judging the fifth. */
        const val FOLDS = 5

        /** The rank: how many coordinates the items and the values meet in. */
        const val RANK = 16
    }
}
