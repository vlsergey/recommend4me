package io.github.vlsergey.recommend4me.worklist

import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jooq.SQLDialect
import org.jooq.impl.DSL

/**
 * The items of a page read of the index by the index of their key, however many more than DuckDB's own 50: the rows of
 * a few hundred items among a million found by it, not by a scan of the table whole; and read whole, each item's rows.
 */
class ListAmongTest {
    private val db =
        DSL.using(DriverManager.getConnection("jdbc:duckdb:"), SQLDialect.DUCKDB).apply {
            execute("CREATE TABLE item_value (item_key VARCHAR NOT NULL, value_key VARCHAR NOT NULL)")
            execute(
                "INSERT INTO item_value SELECT 'books/' || (i % $ITEMS)::VARCHAR, 'v' || i::VARCHAR " +
                    "FROM range(${ITEMS * VALUES}) r(i)"
            )
            execute("CREATE INDEX item_value_key ON item_value (item_key)")
        }

    @Test
    fun `the rows of a page's items are found by the index of their key`() {
        val keys = (0 until PAGE).map { "books/${it * STEP}" }
        val key = DSL.field(DSL.name("item_key"), String::class.java)
        val (plan, rows) =
            ListAmong.of(db, keys) {
                val where = ListAmong.keyIn(key)
                val sql = db.renderInlined(db.select(key).from(DSL.table("item_value")).where(where))
                db.fetch("EXPLAIN ANALYZE $sql").joinToString("\n") { it.get(1, String::class.java) } to
                    db.select(key).from(DSL.table("item_value")).where(where).fetch(key)
            }
        assertTrue("Index Scan" in plan, plan)
        assertEquals(PAGE * VALUES, rows.size)
        assertEquals(keys.toSet(), rows.toSet())
    }

    private companion object {
        const val ITEMS = 1_000_000
        const val VALUES = 3
        const val PAGE = 300
        const val STEP = 3_001
    }
}
