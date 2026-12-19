package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.database.itemRange
import io.github.vlsergey.recommend4me.database.oneOf
import io.github.vlsergey.recommend4me.database.source.tables.references.ITEM
import io.github.vlsergey.recommend4me.source.SourceSchema
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.impl.DSL
import org.jooq.impl.SQLDataType

/**
 * THE FACETS THE SITE GIVES A WORK ONE VALUE OF AT MOST ([io.github.vlsergey.recommend4me.source.FacetDef.single]) AS
 * COLUMNS OF THE ITEM'S ROW — ficbook's direction, age rating and status —, not rows of the table of the values (owner,
 * 2026-12-06: "direction, age rating, status are all singular: columns of the table of the works, not a table of
 * key/key/value; maybe even an enum"). The columns are the source's own: its migrations make one of every such facet
 * ([keysOf]), named by [columnOf], of the type its values have — an `ENUM` of a closed list of them, a key it does not
 * list refused as it is written; a `BOOLEAN` of a flag of the site, "yes" or "no" —, and an index of it.
 */
object SingleFacets {
    /** The keys of the facets of the [schema] the site gives one value of at most. */
    fun keysOf(schema: SourceSchema): List<String> =
        schema.facets.filter { it.single && it.told == null }.map { it.key }

    /** The column of an item's row holding the value of the facet [key]: `FACET_` and the key's words in capitals. */
    fun columnOf(key: String): String = "FACET_" + key.uppercase().replace(Regex("[^A-Z0-9]"), "_")
}

/**
 * The values of the facets [keys] of the source database [db] the site gives one of at most, each in its column of the
 * item's row ([SingleFacets]). A key whose column the source's migrations did not make fails at once, as the source's
 * file is opened.
 */
internal class ItemFacetColumns(private val db: DSLContext, keys: Collection<String>) {

    /**
     * The column of a facet, and the keys its type lists — null of a column of any key; of a flag of the site, a
     * `BOOLEAN`, its two keys "yes" and "no".
     */
    private class Column(val field: Field<String?>, private val listed: Set<String>?, private val flag: Boolean) {
        /** Those of the [keys] an item may have: a key an `ENUM` does not list, asked of H2, fails the query. */
        fun possible(keys: Collection<String>): List<String> = keys.distinct().filter { listed == null || it in listed }

        /** The column's value of the [key]: of a flag `TRUE` or `FALSE`, a key of neither refused. */
        fun stored(key: String): String =
            if (!flag) key
            else checkNotNull(FLAG[key]) { "a flag of the site is ${FLAG.keys.joinToString(" or ")}, not $key" }

        /** The key of the column's value [stored]. */
        fun key(stored: String): String = if (flag) FLAG.entries.first { it.value == stored }.key else stored
    }

    /** The column of every facet of one value, by its key: read of the file as it is first used. */
    private val columns: Map<String, Column> by lazy { columnsOf(db, keys) }

    /** Whether the facet's values are a column of the item's row. */
    fun has(facet: String): Boolean = facet in columns

    /** The column of the facet: one of many values has none, its values rows of their own. */
    private fun columnOf(facet: String): Column =
        checkNotNull(columns[facet]) { "the facet $facet is not one the site gives one value of: it has no column" }

    /**
     * The value of the facet of the item written in place of the one it had: the one of the [keys], none of none; more
     * of a facet of one fail, as the site's word. Whether it changed.
     */
    fun set(itemId: Long, facet: String, keys: List<String>): Boolean {
        check(keys.size <= 1) { "the site gives the item $itemId the values $keys of the facet $facet of one" }
        val c = columnOf(facet)
        val key = keys.firstOrNull()?.let(c::stored)
        val f = c.field
        val before = db.select(f).from(ITEM).where(ITEM.INTERNAL_ID.eq(itemId)).fetchOne()?.value1()
        if (before == key) return false
        db.update(ITEM).set(f, key).where(ITEM.INTERNAL_ID.eq(itemId)).execute()
        return true
    }

    fun valuesByUses(facet: String, offset: Int, limit: Int): List<Pair<String, Int>> {
        val c = columnOf(facet)
        val f = c.field
        val uses = DSL.count()
        return db.select(f, uses)
            .from(ITEM)
            .where(f.isNotNull)
            .groupBy(f)
            .orderBy(uses.desc(), f.cast(SQLDataType.VARCHAR))
            .offset(offset)
            .limit(limit)
            .fetch { c.key(it.value1()!!) to it.value2()!! }
    }

    fun valueUsesOf(facet: String, keys: Collection<String>): Map<String, Int> {
        val c = columnOf(facet)
        return c.possible(keys)
            .map(c::stored)
            .chunked(ITEM_BATCH)
            .flatMap { chunk ->
                db.select(c.field, DSL.count()).from(ITEM).where(c.field.oneOf(chunk)).groupBy(c.field).fetch {
                    c.key(it.value1()!!) to it.value2()!!
                }
            }
            .toMap()
    }

    /** The values of every facet of the items [ids], by their ids in one query: item to facet to its one key. */
    fun facetsOf(ids: Collection<Long>): Map<Long, Map<String, String>> {
        if (columns.isEmpty()) return emptyMap()
        val out = HashMap<Long, Map<String, String>>()
        ids.distinct().chunked(ITEM_BATCH).forEach { chunk ->
            val fields = columns.values.map { it.field } + ITEM.INTERNAL_ID
            db.select(fields).from(ITEM).where(ITEM.INTERNAL_ID.itemRange(chunk)).fetch { r ->
                val own = columns.mapNotNull { (facet, c) -> r.get(c.field)?.let { facet to c.key(it) } }.toMap()
                if (own.isNotEmpty()) out[r.get(ITEM.INTERNAL_ID)!!] = own
            }
        }
        return out
    }

    /** Those of the items [ids] that have any of the [keys] of the facet. */
    fun withAnyOf(ids: Collection<Long>, facet: String, keys: Collection<String>): Set<Long> {
        val c = columnOf(facet)
        val possible = c.possible(keys).map(c::stored)
        if (possible.isEmpty()) return emptySet()
        return ids.distinct().chunked(ITEM_BATCH).flatMapTo(HashSet()) { chunk ->
            db.select(ITEM.INTERNAL_ID)
                .from(ITEM)
                .where(ITEM.INTERNAL_ID.oneOf(chunk), c.field.oneOf(possible))
                .fetch(ITEM.INTERNAL_ID)
                .filterNotNull()
        }
    }

    private companion object {
        /**
         * The keys of a flag of the site and their values of its `BOOLEAN` column, as H2 reads one as a text
         * ([io.github.vlsergey.recommend4me.contenttype.Books.YES],
         * [io.github.vlsergey.recommend4me.contenttype.Books.NO]).
         */
        private val FLAG = mapOf("yes" to "TRUE", "no" to "FALSE")

        private val NAME = DSL.field(DSL.name("COLUMN_NAME"), String::class.java)
        private val TYPE = DSL.field(DSL.name("DATA_TYPE"), String::class.java)
        private val TABLE = DSL.field(DSL.name("TABLE_NAME"), String::class.java)
        private val DTD = DSL.field(DSL.name("DTD_IDENTIFIER"), String::class.java)

        /**
         * The column of every facet of [keys] the item's row has, with the values its `ENUM` lists; one the source's
         * migrations did not make fails, as the source's file is first read.
         */
        fun columnsOf(db: DSLContext, keys: Collection<String>): Map<String, Column> {
            if (keys.isEmpty()) return emptyMap()
            val made =
                db.select(NAME, TYPE, DTD)
                    .from(DSL.table(DSL.name("INFORMATION_SCHEMA", "COLUMNS")))
                    .where(TABLE.eq(ITEM.name.uppercase()))
                    .fetch()
                    .associateBy { it.value1() }
            val missing = keys.filter { SingleFacets.columnOf(it) !in made }
            check(missing.isEmpty()) {
                "the source's facets of one value $missing have no column ${missing.map(SingleFacets::columnOf)} of " +
                    "item: the source's migrations are to make one of every facet its site gives one value of"
            }
            return keys.associateWith { key ->
                val column = made.getValue(SingleFacets.columnOf(key))
                val flag = column.value2() == "BOOLEAN"
                val listed =
                    when {
                        flag -> FLAG.keys
                        column.value2() == "ENUM" -> listedOf(db, column.value3())
                        else -> null
                    }
                Column(DSL.field(DSL.name(SingleFacets.columnOf(key)), SQLDataType.VARCHAR), listed, flag)
            }
        }

        /** The values the `ENUM` of the item's column of the type [dtd] lists. */
        private fun listedOf(db: DSLContext, dtd: String?): Set<String> =
            db.select(DSL.field(DSL.name("VALUE_NAME"), String::class.java))
                .from(DSL.table(DSL.name("INFORMATION_SCHEMA", "ENUM_VALUES")))
                .where(
                    DSL.field(DSL.name("OBJECT_NAME"), String::class.java).eq(ITEM.name.uppercase()),
                    DSL.field(DSL.name("ENUM_IDENTIFIER"), String::class.java).eq(dtd),
                )
                .fetchSet { it.value1() }
    }
}
