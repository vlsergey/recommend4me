package db.app

import java.sql.Connection
import java.sql.ResultSet
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V22__task_rows_filled::class.java)

/**
 * THE ROWS OF THE TASKS MADE OF THE QUEUE AND THE RUNS KEPT BEFORE (owner, 2026-12-15: "the key is the code, the type
 * of the source and the key of the source"): the works planned (`queued_task`) and the last runs of every kind
 * (`task_run`) were kept by their kind, content type, source, facet and item, a work of a source with no type. Every
 * kind of a type or a source becomes one row of the new table (`task`, V21): a work of a source given the type of the
 * source ([sourceTypes]) — one of a source no longer installed left out —, the facets and the items of one kind and
 * source made one: of the planned, the earliest anchor, the latest due, the reasons summed and the first priority; of
 * the runs, the last one, and how long the last five not given up took. The two tables go by the next migration. Told
 * in the log.
 */
@Suppress("ClassName")
class V22__task_rows_filled(private val sourceTypes: Map<String, String>) : BaseJavaMigration() {

    /** A kind of work and what it is of, as the new table keys it. */
    private data class Key(val what: String, val type: String?, val source: String?)

    /** Of a key, its plan as kept: when planned first, when due, why, of what priority, of which plan. */
    private class Planned(
        var since: Instant,
        var due: Instant,
        val reasons: MutableMap<String, Int>,
        var priority: String,
        var planNo: Long,
    )

    /** A run as kept. */
    private class Run(
        val began: Instant,
        val ended: Instant,
        val reasons: String,
        val failed: Boolean,
        val givenUp: Boolean,
        val wentOn: Boolean,
    )

    override fun migrate(context: Context) {
        val c = context.connection
        val planned = planned(c)
        val runs = runs(c)
        val keys = (planned.keys + runs.keys).toSortedSet(compareBy({ it.what }, { it.type }, { it.source }))
        c.prepareStatement(INSERT).use { s ->
            keys.forEach { key ->
                write(c, s, key, planned[key], runs[key].orEmpty())
                s.addBatch()
            }
            s.executeBatch()
        }
        log.info("the queue made one row of every task: {} rows, {} planned", keys.size, planned.size)
    }

    /**
     * The key of a row kept by its kind, type and source: a source's given its type; none of a source not installed.
     */
    private fun keyOf(what: String, type: String?, source: String?): Key? =
        if (source == null) Key(what, type, null) else sourceTypes[source]?.let { Key(what, it, source) }

    /** Of every key, its plan: of several works of it — of its facets, its items — one. */
    private fun planned(c: Connection): Map<Key, Planned> {
        val out = HashMap<Key, Planned>()
        rows(c, "SELECT what, type_id, source_id, plan_no, due, since, reasons, priority FROM queued_task") { r ->
            val key = keyOf(r.getString("what"), r.getString("type_id"), r.getString("source_id"))
            if (key != null) {
                val plan =
                    Planned(
                        instant(r, "since"),
                        instant(r, "due"),
                        parsed(r.getString("reasons")).toMutableMap(),
                        r.getString("priority"),
                        r.getLong("plan_no"),
                    )
                out.merge(key, plan, ::together)
            }
        }
        return out
    }

    /** Two plans of one key made one: the earliest anchor, the latest due, the reasons summed, the first priority. */
    private fun together(old: Planned, new: Planned): Planned {
        old.since = minOf(old.since, new.since)
        old.due = maxOf(old.due, new.due)
        new.reasons.forEach { (k, n) -> old.reasons.merge(k, n, Int::plus) }
        if (PRIORITIES.indexOf(new.priority) < PRIORITIES.indexOf(old.priority)) old.priority = new.priority
        old.planNo = maxOf(old.planNo, new.planNo)
        return old
    }

    /** Of every key, its runs kept, the last first. */
    private fun runs(c: Connection): Map<Key, List<Run>> {
        val out = HashMap<Key, MutableList<Run>>()
        val select =
            "SELECT what, type_id, source_id, began, ended, reasons, failed, given_up, went_on FROM task_run " +
                "ORDER BY ended DESC, id DESC"
        rows(c, select) { r ->
            val key = keyOf(r.getString("what"), r.getString("type_id"), r.getString("source_id"))
            if (key != null)
                out.getOrPut(key) { ArrayList() } +=
                    Run(
                        instant(r, "began"),
                        instant(r, "ended"),
                        r.getString("reasons"),
                        r.getBoolean("failed"),
                        r.getBoolean("given_up"),
                        r.getBoolean("went_on"),
                    )
        }
        return out
    }

    /** Every row the [select] reads, given to [row]. */
    private fun rows(c: Connection, select: String, row: (ResultSet) -> Unit) =
        c.createStatement().use { s -> s.executeQuery(select).use { r -> while (r.next()) row(r) } }

    private fun write(c: Connection, s: java.sql.PreparedStatement, key: Key, plan: Planned?, runs: List<Run>) {
        val last = runs.firstOrNull()
        val scope =
            when {
                key.source != null -> "source"
                key.type != null -> "type"
                else -> "common"
            }
        val durations = runs.filter { !it.givenUp }.take(KEPT).map { Duration.between(it.began, it.ended).toMillis() }
        val values =
            listOf(
                key.what,
                scope,
                key.type,
                key.source,
                if (plan == null) "done" else "scheduled",
                plan?.since?.let(::utc),
                plan?.due?.let(::utc),
                plan?.reasons?.entries?.joinToString(",") { "${it.key}=${it.value}" },
                plan?.priority,
                plan?.planNo,
                last?.began?.let(::utc),
                last?.began?.let(::utc),
                last?.ended?.let(::utc),
                last?.let {
                    when {
                        it.givenUp -> "givenUp"
                        it.failed -> "failed"
                        else -> "done"
                    }
                },
                last?.wentOn,
                last?.reasons,
                c.createArrayOf("BIGINT", durations.toTypedArray()),
            )
        values.forEachIndexed { i, v -> s.setObject(i + 1, v) }
    }

    private companion object {
        const val INSERT =
            "INSERT INTO task (what, scope, type_id, source_id, status, next_anchor, due, reasons, priority, " +
                "plan_no, " +
                "last_anchor, last_began, last_ended, last_outcome, last_went_on, last_reasons, durations) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)"

        /** The runs whose times a row keeps. */
        const val KEPT = 5

        /** The priorities of the queue as it kept them, the first first. */
        val PRIORITIES = listOf("asked", "user", "background", "works")

        /** A date as the table keeps it: of the zone of UTC, whatever the machine's. */
        fun utc(at: Instant): OffsetDateTime = at.atOffset(ZoneOffset.UTC)

        fun instant(r: ResultSet, column: String): Instant = r.getObject(column, OffsetDateTime::class.java).toInstant()

        /** The reasons as the queue kept them: "key=count" by commas. */
        fun parsed(text: String): Map<String, Int> =
            text
                .split(',')
                .filter { it.isNotEmpty() }
                .associate { it.substringBefore('=') to (it.substringAfter('=').toIntOrNull() ?: 1) }
    }
}
