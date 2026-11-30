package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.api.model.TaskPriority
import io.github.vlsergey.recommend4me.task.KeyedKind
import io.github.vlsergey.recommend4me.task.QueuedTasks
import io.github.vlsergey.recommend4me.task.Task
import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.Timestamp
import java.time.Instant
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V12__named_values_left::class.java)

/**
 * A facet of a source a migration of the application's database reads: the source, the facet, the prefix of its keys of
 * the values the site gave by their names alone ([io.github.vlsergey.recommend4me.source.FacetDef.byName]), the
 * source's file without its `.mv.db`.
 */
class NamedFacetFile(val source: String, val facet: String, val prefix: String, val file: Path)

/**
 * THE AUTHORS GIVEN BY THEIR NAMES THAT THE SITE KEYED BEFORE THE NAMES WERE KEYED ON A WRITE, ASKED OF THE QUEUE
 * (owner, 2026-11-30): [NamedValues] keys an author's name on every work as an item of the account keyed is written,
 * since 2026-11-20 — the accounts whose items were written before, or known of the dump alone, kept their names on the
 * works the dump gave (ficbook: 458 names on 7 419 works). Of every source's facet of the authors given by their names
 * ([facets]) — its file opened by a connection of its own, read and closed before the application opens it — the site's
 * keys of the names some item still has by the name alone, a name one key of the facet has: the work of the queue
 * keying them ([KeyedKind.KEY_NAMED_VALUES]) written with them as a work the last run of the application left, which
 * [NamedValues] takes at the start and does as it does of the items written — every item keyed told as written, the
 * accounts made one.
 */
@Suppress("ClassName")
class V12__named_values_left(private val facets: List<NamedFacetFile>) : BaseJavaMigration() {

    override fun migrate(context: Context) {
        val c = context.connection
        facets
            .filter { Files.exists(Path.of("${it.file}.mv.db")) }
            .forEach { f ->
                val started = System.currentTimeMillis()
                val keys = fileOf(f.file).use { owners(it, f) }
                if (keys.isNotEmpty()) queued(c, f, keys)
                log.info(
                    "{}: {} keys of {} whose names items still have, asked of the queue in {} ms",
                    f.source,
                    keys.size,
                    f.facet,
                    System.currentTimeMillis() - started,
                )
            }
    }

    /**
     * Of the facet's names some item has by the name alone, a name one key of the facet that is no name has: that key.
     * The values given are read by the index of the values, from the prefix on.
     */
    private fun owners(c: Connection, f: NamedFacetFile): List<String> {
        val like = f.prefix.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
        return c.prepareStatement(
                "SELECT MIN(o.value_key) FROM " +
                    "(SELECT DISTINCT value_key FROM item_facet WHERE facet = ? AND value_key LIKE ? ESCAPE '\\') g " +
                    "JOIN facet_value o ON o.facet = ? AND o.name = SUBSTRING(g.value_key, ?) " +
                    "AND o.value_key NOT LIKE ? ESCAPE '\\' " +
                    "GROUP BY g.value_key HAVING COUNT(*) = 1"
            )
            .use { s ->
                bound(s, f.facet, like, f.facet, f.prefix.length + 1, like)
                s.executeQuery().use { r -> buildList { while (r.next()) add(r.getString(1)) } }
            }
    }

    /** The work of the queue of the facet written as one left by the last run of the application, with its [keys]. */
    private fun queued(c: Connection, f: NamedFacetFile, keys: List<String>) {
        val task = QueuedTasks.key(Task(KeyedKind.KEY_NAMED_VALUES, source = f.source, facet = f.facet))
        val now = Timestamp.from(Instant.now())
        c.prepareStatement(
                "MERGE INTO queued_task (task_key, what, source_id, facet, plan_no, due, since, reasons, priority) " +
                    "KEY (task_key) VALUES (?, ?, ?, ?, 0, ?, ?, ?, ?)"
            )
            .use { s ->
                val what = KeyedKind.KEY_NAMED_VALUES.what.value
                bound(s, task, what, f.source, f.facet, now, now, "$REASON=1", TaskPriority.BACKGROUND.value)
                s.executeUpdate()
            }
        val merge = "MERGE INTO queued_key (task_key, item_key) KEY (task_key, item_key) VALUES (?, ?)"
        c.prepareStatement(merge).use { s ->
            keys.forEach { key ->
                bound(s, task, key)
                s.addBatch()
            }
            s.executeBatch()
        }
    }

    private companion object {
        /** Why the work is planned, as the interface words it: of the items written. */
        const val REASON = "items"

        /** The source's file, opened by a connection of its own. */
        fun fileOf(file: Path): Connection {
            val path = file.toAbsolutePath().toString().replace('\\', '/')
            return DriverManager.getConnection("jdbc:h2:file:$path;DB_CLOSE_ON_EXIT=FALSE;COMPRESS=TRUE", "sa", "")
        }

        /** The [values] bound to the statement's parameters, in their order. */
        fun bound(s: PreparedStatement, vararg values: Any) = values.forEachIndexed { i, v -> s.setObject(i + 1, v) }
    }
}
