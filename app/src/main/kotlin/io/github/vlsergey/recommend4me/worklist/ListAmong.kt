package io.github.vlsergey.recommend4me.worklist

import org.duckdb.DuckDBConnection
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.impl.DSL

/**
 * THE ITEMS A STATEMENT OF THE INDEX OF THE LIST IS OF, by their keys: appended to a table of the statement's
 * connection, temporary — no table of the index's script, whose change makes the index anew — and joined ([keyIn]),
 * never named in a statement a thousand at a time (2026-11-23: a list of keys in a statement scanned its table whole,
 * ten statements a table for the ten thousand documents of a portion of the writing; joined, the rows of a portion were
 * read 4–5 times faster and removed 6 times). One set of keys of a connection at a time: a block given one asks for no
 * other.
 */
internal object ListAmong {

    /**
     * The [block] of statements reading the items [keys] by [keyIn], of the connection of [db]; emptied as it ends. Of
     * [BY_INDEX] keys at most, their rows found by the index of the key ([byIndex]).
     */
    fun <T> of(db: DSLContext, keys: Collection<String>, block: () -> T): T {
        db.execute("CREATE TEMPORARY TABLE IF NOT EXISTS $TEMPORARY.$SCHEMA.$TABLE (item_key VARCHAR NOT NULL)")
        val byIndex = keys.size <= BY_INDEX
        if (byIndex) db.execute("SET SESSION $OR_FILTER = $BY_INDEX")
        try {
            db.connectionResult { it.unwrap(DuckDBConnection::class.java) }
                .createAppender(TEMPORARY, SCHEMA, TABLE)
                .use { a ->
                    keys.forEach { key ->
                        a.beginRow()
                        a.append(key)
                        a.endRow()
                    }
                }
            return block()
        } finally {
            db.execute("DELETE FROM $TEMPORARY.$SCHEMA.$TABLE")
            if (byIndex) db.execute("RESET SESSION $OR_FILTER")
        }
    }

    /**
     * THE ROWS OF A FEW ITEMS FOUND BY THE INDEX OF THE KEY (2026-11-30): DuckDB looks a join's keys up in the index of
     * the table joined only while they are [OR_FILTER] (50) at most — passed to its scan as a list —, and of more scans
     * the table whole; of a page of the list, its works with their other items were more, and every page read the
     * values of every item of the books' index, 8.7 GB on the hard disk, a quarter of the page's time. Of [BY_INDEX]
     * keys at most the list is passed and looked up; of more — a portion of the writing, ten thousand — a scan of the
     * whole is the cheaper.
     */
    const val BY_INDEX = 1_000

    /** The most keys of a join DuckDB passes to the scan of the other side as a list of them. */
    private const val OR_FILTER = "dynamic_or_filter_threshold"

    /** The item's [key] being among the keys of the block ([of]). */
    fun keyIn(key: Field<String?>): Condition =
        key.`in`(
            DSL.select(DSL.field(DSL.name("item_key"), String::class.java))
                .from(DSL.table(DSL.name(TEMPORARY, SCHEMA, TABLE)))
        )

    /** The catalogue of a connection's temporary tables in DuckDB, and its schema. */
    private const val TEMPORARY = "temp"
    private const val SCHEMA = DuckDBConnection.DEFAULT_SCHEMA

    /** The temporary table of the keys. */
    private const val TABLE = "among_item"
}
