package io.github.vlsergey.recommend4me.suggestion

/**
 * The one-standard-error rule (Breiman et al.): of the settings that hold out no worse than the best by more than its
 * standard error, the one [simpler] puts first — the data cannot tell them apart, and the simpler guesses less where an
 * item is unlike those it learnt from.
 */
fun <T> oneStandardError(tried: List<T>, held: (T) -> HeldLoss, simpler: Comparator<T>): T {
    val least = tried.minBy { held(it).mean }
    val bound = held(least).mean + held(least).error
    return tried.filter { held(it).mean <= bound }.sortedWith(simpler).first()
}

/**
 * PAST THE EDGE OF THE SETTINGS TRIED (owner, 2026-12-03: no edge of a grid set by hand — the bilinear suggester's
 * penalty and naive Bayes's scale had both been chosen at the edge of theirs, the held-out loss still falling there, a
 * tag the user only ever said no to offered at the share of yes of every answer): of the setting [kept] among those
 * [tried], the next along every one of the [steps], either way, in which it is the last tried and holds out better than
 * the one a step back by more than its standard error ([mean], [error]) — the best may lie beyond. None when the choice
 * is settled: past it the held-out loss changes by less than the data can tell, or no setting is there.
 */
fun <T> pastTheEdge(
    kept: T,
    tried: Set<T>,
    mean: (T) -> Double,
    error: (T) -> Double,
    steps: List<GridStep<T>>,
): List<T> =
    steps
        .flatMap { listOf(it.forth to it.back, it.back to it.forth) }
        .mapNotNull { (out, back) ->
            val inside = back(kept)?.takeIf { it in tried } ?: return@mapNotNull null
            out(kept)?.takeIf { it !in tried && mean(kept) < mean(inside) - error(kept) }
        }
        .distinct()

/** A step along a grid of settings, and the step back: either null where no setting is. */
class GridStep<T>(val forth: (T) -> T?, val back: (T) -> T?)
