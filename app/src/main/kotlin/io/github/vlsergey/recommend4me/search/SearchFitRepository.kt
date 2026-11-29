package io.github.vlsergey.recommend4me.search

import io.github.vlsergey.recommend4me.database.model.tables.references.SEARCH_FIT
import java.time.Instant
import org.jooq.DSLContext

/**
 * How the search last learnt of the user's judgments ([SearchLearning]): when, how long it took, of how many lines
 * judged, how the order learnt ranks the lines it never saw ([heldOut], the mean NDCG) beside the reranker's own
 * ([reranked]), and the measure of every line whole as the window of the search's quality shows it ([quality], JSON).
 */
class SearchFitKept(
    val fittedAt: Instant,
    val millis: Long,
    val lines: Int,
    val heldOut: Double?,
    val reranked: Double?,
    val quality: String,
)

/** The last fit of the search ([SearchFitKept]), in the model database of the type: one of it. */
class SearchFitRepository(private val db: DSLContext) {

    /** The [fit] kept in place of any before it. */
    fun keep(fit: SearchFitKept) = db.transaction { c ->
        val tx = c.dsl()
        tx.deleteFrom(SEARCH_FIT).execute()
        tx.insertInto(SEARCH_FIT)
            .set(SEARCH_FIT.ID, fit.fittedAt.toEpochMilli())
            .set(SEARCH_FIT.FITTED_AT, fit.fittedAt)
            .set(SEARCH_FIT.MILLIS, fit.millis)
            .set(SEARCH_FIT.LINES, fit.lines)
            .set(SEARCH_FIT.HELD_OUT, fit.heldOut)
            .set(SEARCH_FIT.RERANKED, fit.reranked)
            .set(SEARCH_FIT.QUALITY, fit.quality)
            .execute()
    }

    /** The last fit; null before the first. */
    fun kept(): SearchFitKept? =
        db.selectFrom(SEARCH_FIT).fetchOne {
            SearchFitKept(it.fittedAt!!, it.millis!!, it.lines!!, it.heldOut, it.reranked, it.quality!!)
        }
}
