package io.github.vlsergey.recommend4me.database

import org.jooq.DataType
import org.jooq.Field
import org.jooq.Table
import org.jooq.impl.DSL
import org.jooq.impl.SQLDataType

/**
 * THE KEYS A QUERY ASKS FOR, AS A TABLE IT JOINS BY THEM: the keys bound as one array and unnested — `UNNEST(?)` — into
 * a table of one column [key], the table asked of joined to it by its index: `JOIN t ON t.a = ? AND t.b = asked.key`.
 * H2 2.4 takes `a = ? AND b IN (…)` by the index of `a` alone and walks every row of its value, comparing each with the
 * list; a list of whole keys `(a, b) IN ((?, ?), …)` ([WholeKeys]) only when the columns are the whole index, not a
 * part of it. Joined to the table of the keys, every key is a lookup of the index — whole or its first columns —, of
 * thousands of them a few milliseconds (2026-11-29: the words of the items of a page of pairs, a source's every word
 * walked; 1500 rows of 600 000 by the first two columns of four, 33 ms walked, 2 ms joined).
 */
class AskedKeys<T> private constructor(val table: Table<*>, val key: Field<T?>) {
    companion object {
        /** The texts [keys] as a table, each once. */
        fun texts(keys: Collection<String>): AskedKeys<String> = of(keys, SQLDataType.VARCHAR)

        /** The numbers [keys] as a table, each once. */
        fun numbers(keys: Collection<Long>): AskedKeys<Long> = of(keys, SQLDataType.BIGINT)

        private fun <T : Any> of(keys: Collection<T>, type: DataType<T>): AskedKeys<T> {
            val distinct = keys.distinct()
            @Suppress("UNCHECKED_CAST")
            val array = java.lang.reflect.Array.newInstance(type.type, distinct.size) as Array<T>
            distinct.forEachIndexed { i, k -> array[i] = k }
            return AskedKeys(
                DSL.table("unnest({0})", DSL.`val`(array, type.array())).`as`(ALIAS, COLUMN),
                DSL.field(DSL.name(ALIAS, COLUMN), type),
            )
        }

        private const val ALIAS = "asked"
        private const val COLUMN = "key"
    }
}

/**
 * THE PAIRS OF KEYS A QUERY ASKS FOR, AS A TABLE IT JOINS BY THEM, as [AskedKeys] of one: `UNNEST(?, ?)` of two columns
 * [first] and [second] — the first two columns of a longer key, its rows found by the index of them.
 */
class AskedPairs private constructor(val table: Table<*>, val first: Field<String?>, val second: Field<String?>) {
    companion object {
        /** The [pairs] of texts as a table, each once. */
        fun of(pairs: Collection<Pair<String, String>>): AskedPairs {
            val distinct = pairs.distinct()
            val type = SQLDataType.VARCHAR
            return AskedPairs(
                DSL.table(
                        "unnest({0}, {1})",
                        DSL.`val`(distinct.map { it.first }.toTypedArray(), type.array()),
                        DSL.`val`(distinct.map { it.second }.toTypedArray(), type.array()),
                    )
                    .`as`(ALIAS, FIRST, SECOND),
                DSL.field(DSL.name(ALIAS, FIRST), type),
                DSL.field(DSL.name(ALIAS, SECOND), type),
            )
        }

        private const val ALIAS = "asked_pairs"
        private const val FIRST = "first"
        private const val SECOND = "second"
    }
}
