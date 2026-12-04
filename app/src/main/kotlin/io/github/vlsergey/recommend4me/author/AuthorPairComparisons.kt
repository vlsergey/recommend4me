package io.github.vlsergey.recommend4me.author

import io.github.vlsergey.recommend4me.api.model.PairComparison as ApiPairComparison
import io.github.vlsergey.recommend4me.duplicate.PairComparisons
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.WholeKind
import org.springframework.stereotype.Component

/**
 * THE PLUGINS OF PAIRS COMPARED ON THE AUTHORS' DUPLICATES ([PairComparisons]), of what the model of the authors' pairs
 * learns of, read as their search reads it ([AuthorSearch.learning]); one the last run of the application left under
 * way begun anew at its start.
 */
@Component
class AuthorPairComparisons(
    private val stores: Stores,
    private val search: AuthorSearch,
    private val comparisons: PairComparisons,
    tasks: Tasks,
) {
    init {
        tasks.resumption.resumes(WholeKind.COMPARE_AUTHOR_PAIR_METHODS) { left, _ ->
            left.work.type?.let(stores::type)?.let(::start)
        }
    }

    /** The comparison of the [type] last started; none before any. */
    fun of(type: TypeStore): ApiPairComparison? = comparisons.of(type, authors = true)

    /** The comparison of the [type] begun, unless one is under way. */
    fun start(type: TypeStore): ApiPairComparison =
        comparisons.startOfAuthors(type) { reads -> search.learning(reads, type) }
}
