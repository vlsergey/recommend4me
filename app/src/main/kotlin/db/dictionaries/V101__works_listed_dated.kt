package db.dictionaries

import db.worklist.ListPlacesRead
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import java.nio.file.Path
import java.sql.Connection
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V101__works_listed_dated::class.java)

/** A content type whose index of the list a migration reads: its id, its sources, the file of its index. */
class ListedType(val id: String, val sources: List<String>, val list: Path)

/**
 * THE NORMALIZED WORKS DATED AS THE INDEX OF THE LIST WROTE THEM, AND THE CHANGES OF THE DICTIONARIES DATED APPLIED
 * (owner, 2026-12-15: "there must be no tasks of several anchors; make it dates by the model of the data too"; "if we
 * need to do something apart of the sources and of the normalized works, it may be split into two tasks"): a work keeps
 * when the documents of its items were last asked to be written anew by the user's word on it (`listed_at`, V100), and
 * waits since its change after it (V102); a change of the dictionaries keeps when its documents were asked to be
 * written anew (`applied_at`, V100), and waits till then (owner: "make a journal of the changes, but do not forget to
 * clean it, say, 7 days"). Of before, the index of the list of every content type kept where its writing stood among
 * the changes of the works of its sources, in their order by their date and their number, and the last change of the
 * dictionaries it took ([ListedType.list], read by [ListPlacesRead]): every work of the type up to there is dated as of
 * its change, those after it wait; the changes every index took are dated applied as of their change, the rest wait —
 * an index that took none held every change of before. A portion at a time, by their numbers, each kept as it is done,
 * how far told in the log, how many told at its end; done again from its start if broken off.
 */
@Suppress("ClassName")
class V101__works_listed_dated(private val types: List<ListedType>) : BaseJavaMigration() {

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) {
        val c = context.connection
        val autoCommit = c.autoCommit
        c.autoCommit = false
        try {
            var taken: Long? = null
            types.forEach { type ->
                val places = ListPlacesRead.of(type.list, "list:")
                places["list:works"]?.let(ListPlacesRead::place)?.let { (at, number) ->
                    at?.let { dated(c, type, it, number) }
                }
                places["list:dictionary"]?.toLongOrNull()?.let { taken = minOf(taken ?: it, it) }
            }
            taken(c, taken ?: lastNumber(c, "dictionary_change"))
        } finally {
            c.autoCommit = autoCommit
        }
    }

    /**
     * The works of the [type] up to the work [number] changed [at], among their changes, dated as of their change, a
     * portion a time.
     */
    private fun dated(c: Connection, type: ListedType, at: String, number: Long) {
        val last = lastNumber(c, "normalized_work")
        if (type.sources.isEmpty() || last == 0L) return
        val date = "TIMESTAMP WITH TIME ZONE '$at'"
        val sources = type.sources.joinToString { "'${it.replace("'", "''")}'" }
        val progress = LoggedProgress(log, "${type.id}: the works dated as the list wrote them", last)
        var dated = 0L
        var from = 0L
        c.prepareStatement(
                "UPDATE normalized_work w SET listed_at = changed_at WHERE id > ? AND id <= ? AND changed_at IS NOT " +
                    "NULL AND (changed_at < $date OR (changed_at = $date AND id <= $number)) AND EXISTS (SELECT 1 " +
                    "FROM site_work s WHERE s.normalized = w.id AND s.source IN ($sources))"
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
        log.info("{}: {} works dated as the list wrote them, the rest of those changed wait", type.id, dated)
    }

    /**
     * The changes of the dictionaries up to the change [upTo], which every index took, dated applied as of their
     * change, a portion a time.
     */
    private fun taken(c: Connection, upTo: Long) {
        var applied = 0L
        var from = 0L
        c.prepareStatement("UPDATE dictionary_change SET applied_at = changed_at WHERE id > ? AND id <= ?").use { update
            ->
            while (from < upTo) {
                val to = minOf(from + PORTION, upTo)
                update.setLong(1, from)
                update.setLong(2, to)
                applied += update.executeUpdate()
                c.commit()
                from = to
            }
        }
        log.info(
            "The changes of the dictionaries every index of the list took dated applied: {}, the rest wait",
            applied,
        )
    }

    /** The greatest number of a row of the [table]; 0 of none. */
    private fun lastNumber(c: Connection, table: String): Long =
        c.createStatement().use { s ->
            s.executeQuery("SELECT COALESCE(MAX(id), 0) FROM $table").use { r -> if (r.next()) r.getLong(1) else 0L }
        }

    private companion object {
        /** The rows of a portion, by their numbers. */
        const val PORTION = 10_000L
    }
}
