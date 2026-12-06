package db.ficbook

import io.github.vlsergey.recommend4me.progress.LoggedProgress
import java.sql.Connection
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V9__the_age_rating_of_the_site_not_copied::class.java)

/**
 * THE AGE RATING THE SITE STATES NOT COPIED (owner, 2026-12-06: "the values are kept in the database in the form
 * closest to the site"): the work's age rating ficbook gives is its rating the site states, read with the work's values
 * (FacetDef.givenByOriginal), never kept — the copy every work had of it in a row of item_facet, 1.4 million rows,
 * goes.
 *
 * Run outside a transaction, a portion of the works at a time by their numbers, each kept, telling the log how far it
 * is; a run broken off is done again from the start, a portion removed before finding no rows.
 */
@Suppress("ClassName")
class V9__the_age_rating_of_the_site_not_copied : BaseJavaMigration() {

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) {
        val c = context.connection
        val autoCommit = c.autoCommit
        c.autoCommit = false
        try {
            removed(c)
        } finally {
            c.autoCommit = autoCommit
        }
    }

    /** The rows of the copied age rating of every work removed, a portion of the works at a time. */
    private fun removed(c: Connection) {
        val last =
            c.prepareStatement("SELECT MAX(internal_id) FROM item").use { s ->
                s.executeQuery().use { r -> if (r.next()) r.getLong(1) else 0L }
            }
        val progress = LoggedProgress(log, "ficbook: works whose copied age rating is removed", last)
        c.prepareStatement("DELETE FROM item_facet WHERE item_id BETWEEN ? AND ? AND facet = 'age-rating'").use { d ->
            for (from in 1L..last step PORTION) {
                val to = minOf(from + PORTION - 1, last)
                d.setLong(1, from)
                d.setLong(2, to)
                d.executeUpdate()
                c.commit()
                progress.advance(to - from + 1)
            }
        }
        progress.ended()
    }

    private companion object {
        /** The works done at a time: the size of a commit, not meaning. */
        const val PORTION = 50_000L
    }
}
