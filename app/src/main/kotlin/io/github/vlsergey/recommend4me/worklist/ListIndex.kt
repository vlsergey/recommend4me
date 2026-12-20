package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.database.DuckDatabase
import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM
import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM_MODEL
import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM_NUMBER
import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM_TEXT
import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM_VALUE
import io.github.vlsergey.recommend4me.database.worklist.tables.references.LIST_MARK
import io.github.vlsergey.recommend4me.database.worklist.tables.references.PENDING_DATE
import io.github.vlsergey.recommend4me.database.worklist.tables.references.PENDING_VALUES
import io.github.vlsergey.recommend4me.item.ItemKey
import java.time.Instant
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import org.duckdb.DuckDBConnection
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.impl.DSL

/**
 * THE INDEX OF THE LIST OF WORKS OF ONE CONTENT TYPE (user, 2026-11-17; owner, 2026-11-22: "work" — of DuckDB, no more
 * of Lucene): what the screen of the list is filtered, sorted, counted and cut into pages by, read of it alone — no
 * database read at a request, no model run, of a million works. A row of every item ([ListRow], [ListDocuments]): its
 * key and source, the work it is of — a work of several items one row, grouped by it —, the values of every filter
 * facet, every number, its texts and vectors, its dates, and what changes of its work without it — graded, the
 * prediction, the chance of interest, their product — set in place ([setValues]): a training writes the prediction of
 * every work without a row made anew.
 *
 * The databases are the truth: the index is made of them ([ListIndexing]), a file of its own made anew, empty, as its
 * tables are other than its script makes ([DuckDatabase]). The queue and [ListUserMarks] share one writer. A writing
 * that reads the user's marks holds it from that reading through the update ([written]), so it cannot put an older mark
 * back over a newer one. Requests read the last commit on their own connections ([searching]).
 */
class ListIndex(private val store: DuckDatabase) : AutoCloseable {

    /** The connection the writing goes through, of one transaction from a commit to the next. */
    private val writer: DuckDBConnection = store.connection().apply { autoCommit = false }

    private val writing = store.dslOf(writer).also(ListAmong::keep)

    /** One user of the writing's connection at a time: a connection is no thread's of its own. */
    private val lock = ReentrantLock()

    /** The queue has begun a batch. Only its own commit may publish the batch and its stage dates. */
    private var pending = false

    /** Since when each stage of the tasks over the works holds, kept with the commits ([StageTimes]). */
    val stages =
        StageTimes(
            store.dsl.select(LIST_MARK.NAME, LIST_MARK.DATED, LIST_MARK.CONTENT).from(LIST_MARK).fetch().mapTo(
                ArrayList()
            ) {
                StageTimes.Mark(it.value1()!!, it.value2(), it.value3())
            }
        )

    /**
     * The [block] of a reading of the index as it was last committed: one connection of its own, one transaction, so
     * that every query of the block reads the same commit — the places a query numbers the items by are those of the
     * next ([EveryItem]). Taken back as it ends: it writes nothing.
     */
    fun <T> searching(block: (DSLContext) -> T): T =
        store.connection().use { c ->
            c.autoCommit = false
            try {
                block(store.dslOf(c))
            } finally {
                c.rollback()
            }
        }

    /** The [block] of a reading of the index as written so far, committed or not. */
    fun <T> written(block: (DSLContext) -> T): T = lock.withLock { block(writing) }

    /**
     * The rows of the [rows] written in place of those of their items — each of every table —, and those of the items
     * [gone] removed.
     */
    fun replace(rows: List<ListRow>, gone: Collection<ItemKey> = emptyList()) = lock.withLock {
        if (rows.isEmpty() && gone.isEmpty()) return@withLock
        pending = true
        remove(rows.map { it.key.toString() } + gone.map { it.toString() })
        ListDocuments.append(writer, rows)
    }

    /** The rows of every source not among [sources] removed: of a source the application no longer has. */
    fun keepSources(sources: Set<String>) = lock.withLock {
        // Of no such source, nothing: not every table gone through to remove nothing, a writing's every portion
        if (writing.selectDistinct(ITEM.SOURCE).from(ITEM).fetch { it.value1() }.all { it in sources }) return@withLock
        pending = true
        val others = ITEM.SOURCE.notIn(sources)
        OTHERS.forEach { (table, key) ->
            writing.deleteFrom(table).where(key.`in`(DSL.select(ITEM.ITEM_KEY).from(ITEM).where(others))).execute()
        }
        writing.deleteFrom(ITEM).where(others).execute()
    }

    /**
     * Of every item of [values], the [column] of its row set — a sweep of a stage, a date —; an item of no row left.
     */
    fun set(column: Field<Instant?>, values: Map<ItemKey, Instant>) = lock.withLock {
        if (values.isEmpty()) return@withLock
        pending = true
        writer.createAppender(DuckDBConnection.DEFAULT_SCHEMA, PENDING_DATE.name.lowercase()).use { a ->
            values.forEach { (key, at) ->
                a.beginRow()
                a.append(key.toString())
                ListDocuments.appendDate(a, at)
                a.endRow()
            }
        }
        writing
            .update(ITEM)
            .set(column, PENDING_DATE.CONTENT)
            .from(PENDING_DATE)
            .where(ITEM.ITEM_KEY.eq(PENDING_DATE.ITEM_KEY))
            .execute()
        writing.deleteFrom(PENDING_DATE).execute()
    }

    /**
     * Of every item of [values], what changes of its work without it set in place ([ListDocuments.kept]); an item of no
     * row left.
     */
    fun setValues(values: Map<ItemKey, RowValues>) = lock.withLock {
        if (values.isEmpty()) return@withLock
        pending = true
        writer.createAppender(DuckDBConnection.DEFAULT_SCHEMA, PENDING_VALUES.name.lowercase()).use { a ->
            values.forEach { (key, v) ->
                a.beginRow()
                a.append(key.toString())
                ListDocuments.appendValues(a, v)
                a.endRow()
            }
        }
        val p = PENDING_VALUES
        writing
            .update(ITEM)
            .set(ITEM.GRADED, p.GRADED)
            .set(ITEM.RATED_AT, p.RATED_AT)
            .set(ITEM.MARKED, p.MARKED)
            .set(ITEM.PREDICTION, p.PREDICTION)
            .set(ITEM.INTEREST, p.INTEREST)
            .set(ITEM.MODEL_INTEREST, p.MODEL_INTEREST)
            .set(ITEM.EXPECTED, p.EXPECTED)
            .from(p)
            .where(ITEM.ITEM_KEY.eq(p.ITEM_KEY))
            .execute()
        writing.deleteFrom(p).execute()
    }

    /** Of every item of the [source], its prediction, its chances of interest and their product forgotten. */
    fun forgetPredictions(source: String) = lock.withLock {
        pending = true
        writing
            .update(ITEM)
            .setNull(ITEM.PREDICTION)
            .setNull(ITEM.MODEL_INTEREST)
            .setNull(ITEM.EXPECTED)
            .setNull(ITEM.INTEREST)
            .where(ITEM.SOURCE.eq(source))
            .execute()
    }

    /**
     * Read the current marks and the predictions they apply to under the writer's lock. Publish every item of the work
     * together, at once or with the batch already being written. Leave the model's columns and dates alone.
     */
    internal fun updateMarks(read: (DSLContext) -> Map<ItemKey, RowValues>) = lock.withLock {
        read(writing).forEach { (key, values) ->
            writing
                .update(ITEM)
                .set(ITEM.GRADED, values.graded)
                .set(ITEM.RATED_AT, values.ratedAt)
                .set(ITEM.MARKED, values.marked)
                .set(ITEM.INTEREST, ListDocuments.kept(values.interest))
                .set(ITEM.EXPECTED, ListDocuments.kept(values.expected))
                .where(ITEM.ITEM_KEY.eq(key.toString()))
                .execute()
        }
        if (!pending) writer.commit()
    }

    /** What was written made what the requests read, and kept, with where every stage stands. */
    fun commit() = lock.withLock {
        writing.deleteFrom(LIST_MARK).execute()
        val marks = stages.data()
        if (marks.isNotEmpty()) {
            writer.createAppender(DuckDBConnection.DEFAULT_SCHEMA, LIST_MARK.name.lowercase()).use { a ->
                marks.forEach { m ->
                    a.beginRow()
                    a.append(m.name)
                    if (m.text == null) a.appendNull() else a.append(m.text)
                    ListDocuments.appendDate(a, m.dated)
                    a.endRow()
                }
            }
        }
        writer.commit()
        pending = false
    }

    /** The writing under way committed, as an index's writer did as it closed; the connection given back. */
    override fun close() = lock.withLock {
        commit()
        writer.close()
    }

    /** The rows of the items [keys] removed of every table. */
    private fun remove(keys: List<String>) {
        ListAmong.of(writing, keys) {
            OTHERS.forEach { (table, key) -> writing.deleteFrom(table).where(ListAmong.keyIn(key)).execute() }
            writing.deleteFrom(ITEM).where(AMONG).execute()
        }
    }

    companion object {
        /** The items of one statement: the length of its list of keys, not a meaning. */
        const val BATCH = 1000

        /** An item's being among those a reading of the index as written was given ([written]). */
        val AMONG: Condition = ListAmong.keyIn(ITEM.ITEM_KEY)

        /** The tables of an item's rows beside its own, by the column of its key. */
        private val OTHERS =
            listOf(
                ITEM_VALUE to ITEM_VALUE.ITEM_KEY,
                ITEM_NUMBER to ITEM_NUMBER.ITEM_KEY,
                ITEM_MODEL to ITEM_MODEL.ITEM_KEY,
                ITEM_TEXT to ITEM_TEXT.ITEM_KEY,
            )
    }
}
