package db.dictionaries

import db.worklist.ListPlacesRead
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import java.sql.Connection
import java.time.Instant
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V104__group_manners_dated::class.java)

/**
 * THE AUTHORS AND THE SERIES DATED AS THEIR MANNERS WERE MADE (owner, 2026-12-15: "there must be no tasks of several
 * anchors; make it dates by the model of the data too"): a normalized author and a normalized series keep when their
 * manner was last made of their works (`manner_at`, V103), and wait since the change of their list of works after it
 * (V105). Of before, the index of the list of every content type kept where the making of the manners stood among the
 * changes of the lists of works, of the authors and of the series apart, in their order by their date and their number
 * ([ListedType.list], read by [ListPlacesRead]): the series of a type up to there are dated made as of the change of
 * their list, those after it wait; the authors — made by every type — up to where every type stood, and every author
 * waits when a type kept no place. A portion at a time, by their numbers, each kept as it is done, how far told in the
 * log, how many told at its end; done again from its start if broken off.
 */
@Suppress("ClassName")
class V104__group_manners_dated(private val types: List<ListedType>) : BaseJavaMigration() {

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) {
        val c = context.connection
        val autoCommit = c.autoCommit
        c.autoCommit = false
        try {
            dated(c)
        } finally {
            c.autoCommit = autoCommit
        }
    }

    /** The series of every type and the authors dated by where the making of their manners stood. */
    private fun dated(c: Connection) {
        val places = types.associateWith { ListPlacesRead.of(it.list, "groupManners:") }
        types.forEach { type ->
            places.getValue(type)["groupManners:series"]?.let(ListPlacesRead::place)?.let { (at, number) ->
                at?.let {
                    val dated =
                        dated(c, "normalized_series", it, number, "content_type = '${type.id.replace("'", "''")}'")
                    log.info("{}: {} series dated as their manners were made, the rest wait", type.id, dated)
                }
            }
        }
        val authors = places.values.map { kept -> kept["groupManners:authors"]?.let(ListPlacesRead::place) }
        val least =
            authors
                .filterNotNull()
                .filter { it.first != null }
                .minWithOrNull(compareBy({ Instant.parse(it.first) }, { it.second }))
        if (types.isNotEmpty() && authors.all { it != null } && least != null) {
            val dated = dated(c, "normalized_author", least.first!!, least.second, "TRUE")
            log.info("{} authors dated as their manners were made, the rest wait", dated)
        } else log.info("No place of the making of the authors' manners kept of every type: every author waits")
    }

    /**
     * The rows of the [table] whose list of works changed up to the row [number] changed [at], among their changes, and
     * of the condition [of], dated made as of that change, a portion a time: how many.
     */
    private fun dated(c: Connection, table: String, at: String, number: Long, of: String): Long {
        val last =
            c.createStatement().use { s ->
                s.executeQuery("SELECT COALESCE(MAX(id), 0) FROM $table").use { r ->
                    if (r.next()) r.getLong(1) else 0L
                }
            }
        val date = "TIMESTAMP WITH TIME ZONE '$at'"
        val progress = LoggedProgress(log, "$table: dated as their manners were made", last)
        var dated = 0L
        var from = 0L
        c.prepareStatement(
                "UPDATE $table SET manner_at = works_at WHERE id > ? AND id <= ? AND $of AND " +
                    "works_at IS NOT NULL AND (works_at < $date OR (works_at = $date AND id <= $number))"
            )
            .use { update ->
                while (from < last) {
                    val to = minOf(from + PORTION, last)
                    update.setLong(1, from)
                    update.setLong(2, to)
                    dated += update.executeUpdate()
                    c.commit()
                    progress.advance(to - from)
                    from = to
                }
            }
        progress.ended()
        return dated
    }

    private companion object {
        /** The rows of a portion, by their numbers. */
        const val PORTION = 10_000L
    }
}
