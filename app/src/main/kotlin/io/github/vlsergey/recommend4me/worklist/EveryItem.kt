package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM
import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM_NUMBER
import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM_VALUE
import io.github.vlsergey.recommend4me.matrix.GrowingDoubles
import io.github.vlsergey.recommend4me.matrix.GrowingInts
import io.github.vlsergey.recommend4me.matrix.GrowingLongs
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.Table
import org.jooq.impl.DSL
import org.jooq.impl.SQLDataType

/**
 * EVERY ITEM OF A SOURCE AS THE INDEX OF THE LIST KEEPS IT ([ListFacetValues.everyItem]), by their places, the ids
 * ascending ([ids]): its values by their numbers ([values]) — a value one number whichever item has it, its name in
 * [names], "<facet id>:<value>" —, its title as the user corrected it when asked for ([titles]), its numbers by their
 * ids ([numbers]: nought of one not known), the keys of its values of the facets read apart, by the facet ([apart]:
 * none of an item of none), and when asked for its predicted grade and its chance of interest, the user's mark over the
 * model's, as the index keeps them ([predictions], [interests]: not a number of none). Arrays by place, not maps by id:
 * of the 1.4 million works of ficbook the maps of strings and boxed numbers took most of the reading (owner,
 * 2026-11-20).
 */
class ItemRows(
    val ids: LongArray,
    val values: Array<IntArray>,
    val titles: List<String?>,
    val numbers: Map<String, DoubleArray>,
    val names: List<String>,
    val apart: Map<String, List<List<String>>>,
    val predictions: DoubleArray?,
    val interests: DoubleArray?,
)

/**
 * The reading of every item of the [sources], in one transaction ([ListIndex.searching]): their items and their titles
 * — and their predictions and chances of interest, [predicted] — in one pass, ordered by their sources and keys; then
 * the values of the facets [facetIds] and of those read [apart] in one pass of theirs — not another pass of every item
 * for a facet another reader wants (ficbook's fandoms, 3 s), nor a pass a source: every pass walks the whole table of
 * the values, a source of 800 works as long as one of 1.4 million (2026-12-02, 4-8 s each) —, and the numbers
 * [numberIds] alike. The database numbers them itself — an item by its place among the source's keys ascending, a value
 * by its place among the values read — and hands two integers a row, the names of the values once: the 16.5 million
 * values of ficbook as three strings a row, an item's key parsed and a value's name made and looked up of every one,
 * took 15 s of the 17 of the reading, numbered so 0.8 (2026-11-22, measured on a copy of the books' index). The rows
 * read of the JDBC result itself, its columns by their places: jOOQ's records, a boxed number a column, made the 16.6
 * million rows of the values 3.3 s and the 13.9 million of the numbers 6.5, the result alone gives them in 0.6 and 0.4.
 */
internal class EveryItem(
    private val sources: List<String>,
    private val facetIds: List<String>,
    private val numberIds: List<String>,
    private val titled: Boolean,
    private val apart: List<String>,
    private val predicted: Boolean,
) {
    /** Of every source, its items' rows, by their places in it, the ids ascending. */
    fun read(db: DSLContext): Map<String, ItemRows> {
        val ofRow = GrowingInts()
        val keys = GrowingLongs()
        val titles = ArrayList<String?>()
        val predictions = GrowingDoubles()
        val interests = GrowingDoubles()
        db.select(ITEM.SOURCE, ITEM.ITEM_KEY, ITEM.TITLE, ITEM.PREDICTION, ITEM.INTEREST)
            .from(ITEM)
            .where(ITEM.SOURCE.`in`(sources))
            .orderBy(ITEM.SOURCE, ITEM.ITEM_KEY)
            .fetchSize(STREAMED)
            .fetchResultSet()
            .use { rs ->
                while (rs.next()) {
                    val source = rs.getString(1)
                    ofRow += sources.indexOf(source)
                    keys += rs.getString(2).substring(source.length + 1).toLong()
                    if (titled) titles += rs.getString(TITLE_COLUMN)
                    if (predicted) {
                        predictions += rs.getDouble(PREDICTION_COLUMN).takeUnlessNull(rs.wasNull())
                        interests += rs.getDouble(INTEREST_COLUMN).takeUnlessNull(rs.wasNull())
                    }
                }
            }
        val placed = Placed.of(keys.toArray(), ofRow.toArray(), sources.size)
        val places = Places(sources)
        val values = valuesOf(db, places, placed)
        val numbers = numbersOf(db, places, placed)
        val ownTitles = if (titled) placed.inOrder(titles) else null
        val ownPredictions = if (predicted) placed.inOrder(predictions.toArray()) else null
        val ownInterests = if (predicted) placed.inOrder(interests.toArray()) else null
        return sources.indices.associate { k ->
            val range = placed.rangeOf(k)
            sources[k] to
                ItemRows(
                    placed.ids.copyOfRange(range.first, range.last + 1),
                    values.compared.copyOfRange(range.first, range.last + 1),
                    ownTitles?.subList(range.first, range.last + 1) ?: List(range.count()) { null },
                    numbers.mapValues { (_, all) -> all.copyOfRange(range.first, range.last + 1) },
                    values.codes.names,
                    values.apart.mapValues { (_, all) -> all.subList(range.first, range.last + 1) },
                    ownPredictions?.copyOfRange(range.first, range.last + 1),
                    ownInterests?.copyOfRange(range.first, range.last + 1),
                )
        }
    }

    /** A number of a column read, of none [NONE]. */
    private fun Double.takeUnlessNull(none: Boolean) = if (none) NONE else this

    /** The values read, of every item by its place: the numbers of those of [facetIds], the keys of those [apart]. */
    private class Values(val codes: Codes, val compared: Array<IntArray>, val apart: Map<String, List<List<String>>>)

    /**
     * The values the database numbered, by their numbers: of a facet of [facetIds], its number among theirs
     * ([compared], -1 of none) and their names ([names]); of a facet read [apart], its facet's place among them
     * ([apartFacet], -1 of none) and its key ([key]).
     */
    private inner class Codes(rows: List<Pair<String, String>>) {
        val names = ArrayList<String>()
        val compared = IntArray(rows.size) { -1 }
        val apartFacet = IntArray(rows.size) { -1 }
        val key = arrayOfNulls<String>(rows.size)

        init {
            val comparedFacets = facetIds.toSet()
            rows.forEachIndexed { c, (facet, value) ->
                if (facet in comparedFacets) compared[c] = names.size.also { names += "$facet:$value" }
                apartFacet[c] = apart.indexOf(facet)
                if (apartFacet[c] >= 0) key[c] = value
            }
        }
    }

    /** Of every item by its place, its values of the facets read: compared by their numbers, apart by their keys. */
    private fun valuesOf(db: DSLContext, places: Places, placed: Placed): Values {
        val asked = (facetIds + apart).distinct()
        if (asked.isEmpty()) return Values(Codes(emptyList()), Array(placed.size) { EMPTY }, emptyMap())
        val v = ITEM_VALUE
        val named =
            DSL.selectDistinct(v.FACET, v.VALUE_KEY)
                .from(v)
                .join(places.table)
                .on(places.key.eq(v.ITEM_KEY))
                .where(v.FACET.`in`(asked))
                .asTable("named")
        val facet = named.field(v.FACET)!!
        val valueKey = named.field(v.VALUE_KEY)!!
        val numbered =
            DSL.select(facet, valueKey, numbered(DSL.rowNumber().over().orderBy(facet, valueKey)).`as`(CODE))
                .from(named)
                .asTable("codes")
        val code = numbered.field(CODE, Int::class.java)!!
        val codes =
            Codes(
                db.select(numbered.field(facet)!!, numbered.field(valueKey)!!).from(numbered).orderBy(code).fetch {
                    it.value1()!! to it.value2()!!
                }
            )
        val buffers = arrayOfNulls<IntArray>(placed.size)
        val counts = IntArray(placed.size)
        val keys = List(apart.size) { arrayOfNulls<MutableList<String>>(placed.size) }
        db.select(places.place, code)
            .from(v)
            .join(places.table)
            .on(places.key.eq(v.ITEM_KEY))
            .join(numbered)
            .on(numbered.field(facet)!!.eq(v.FACET).and(numbered.field(valueKey)!!.eq(v.VALUE_KEY)))
            .where(v.FACET.`in`(asked))
            .fetchSize(STREAMED)
            .fetchResultSet()
            .use { rs ->
                while (rs.next()) {
                    val i = placed.of(rs.getInt(1))
                    val c = rs.getInt(2)
                    if (codes.compared[c] >= 0) put(buffers, counts, i, codes.compared[c])
                    if (codes.apartFacet[c] >= 0)
                        (keys[codes.apartFacet[c]][i]
                                ?: ArrayList<String>(1).also { keys[codes.apartFacet[c]][i] = it })
                            .add(codes.key[c]!!)
                }
            }
        return Values(
            codes,
            Array(placed.size) { i -> buffers[i]?.copyOf(counts[i]) ?: EMPTY },
            apart.withIndex().associate { (f, id) -> id to List(placed.size) { keys[f][it] ?: emptyList() } },
        )
    }

    /** The value [code] added to the values of the item at [i], the room of its buffer grown as it fills. */
    private fun put(buffers: Array<IntArray?>, counts: IntArray, i: Int, code: Int) {
        val own = buffers[i] ?: IntArray(START).also { buffers[i] = it }
        val grown = if (counts[i] == own.size) own.copyOf(own.size * 2).also { buffers[i] = it } else own
        grown[counts[i]++] = code
    }

    /**
     * Of every number of [numberIds], its value of every item by its place; nought of one not known. The number by its
     * place among [numberIds], not its id: ficbook's dozen numbers of 1.4 million works, an id a row, took 7 s.
     */
    private fun numbersOf(db: DSLContext, places: Places, placed: Placed): Map<String, DoubleArray> {
        val out = Array(numberIds.size) { DoubleArray(placed.size) }
        if (numberIds.isEmpty()) return emptyMap()
        val n = ITEM_NUMBER
        val number =
            DSL.case_(n.NUMBER_ID)
                .mapValues(numberIds.withIndex().associateTo(HashMap<String?, Int>()) { (k, id) -> id to k })
        db.select(places.place, number, n.CONTENT)
            .from(n)
            .join(places.table)
            .on(places.key.eq(n.ITEM_KEY))
            .where(n.NUMBER_ID.`in`(numberIds))
            .fetchSize(STREAMED)
            .fetchResultSet()
            .use { rs -> while (rs.next()) out[rs.getInt(2)][placed.of(rs.getInt(1))] = rs.getDouble(VALUE_COLUMN) }
        return numberIds.withIndex().associate { (k, id) -> id to out[k] }
    }

    /**
     * The items of the [sources], each with its place among them by their sources and keys ascending, as the database
     * orders them.
     */
    private class Places(sources: List<String>) {
        val table: Table<*> =
            DSL.select(
                    ITEM.ITEM_KEY,
                    numbered(DSL.rowNumber().over().orderBy(ITEM.SOURCE, ITEM.ITEM_KEY)).`as`(PLACE),
                )
                .from(ITEM)
                .where(ITEM.SOURCE.`in`(sources))
                .asTable("places")
        val key: Field<String?> = table.field(ITEM.ITEM_KEY)!!
        val place: Field<Int?> = table.field(PLACE, Int::class.java)!!
    }

    /**
     * The ids as the database ordered them — by their sources, of one source by their keys as text, "site/10" before
     * "site/9" —, and their places as numbers compare within their source ([ids], what is searched in by halves); of
     * every source by its place among the asked, the places of its items ([rangeOf]).
     */
    private class Placed(val ids: LongArray, private val order: IntArray?, private val ranges: List<IntRange>) {
        val size = ids.size

        /** The place of the item the database placed at [place]. */
        fun of(place: Int): Int = order?.get(place) ?: place

        /** The places of the items of the source asked [k]th. */
        fun rangeOf(k: Int): IntRange = ranges[k]

        /** The numbers [rows] by the database's places put at their own. */
        fun inOrder(rows: DoubleArray): DoubleArray {
            if (order == null) return rows
            val out = DoubleArray(rows.size)
            rows.forEachIndexed { i, row -> out[order[i]] = row }
            return out
        }

        /** The [rows] by the database's places put at their own. */
        fun <T> inOrder(rows: List<T>): List<T?> {
            if (order == null) return rows
            val out = arrayOfNulls<Any?>(rows.size)
            rows.forEachIndexed { i, row -> out[order[i]] = row }
            @Suppress("UNCHECKED_CAST")
            return out.asList() as List<T?>
        }

        companion object {
            /**
             * The ids [ordered] as the database ordered them, of the sources by their places among the [asked] sources
             * ([sourceOf]): every source's in a run of its own.
             */
            fun of(ordered: LongArray, sourceOf: IntArray, asked: Int): Placed {
                // A source of no item: no place, at the first of them
                val ranges = MutableList(asked) { IntRange(0, -1) }
                var start = 0
                for (i in 1..ordered.size) {
                    if (i == ordered.size || sourceOf[i] != sourceOf[start]) {
                        ranges[sourceOf[start]] = start until i
                        start = i
                    }
                }
                val order = IntArray(ordered.size) { it }
                var moved = false
                ranges
                    .filter { !it.isEmpty() }
                    .forEach { range ->
                        // An item's place among its source's ids ascending, each once: found among them sorted, none
                        // boxed
                        val sorted = ordered.copyOfRange(range.first, range.last + 1).also { it.sort() }
                        for (i in range) {
                            order[i] = range.first + sorted.binarySearch(ordered[i])
                            if (order[i] != i) moved = true
                        }
                    }
                if (!moved) return Placed(ordered, null, ranges)
                val ids = LongArray(ordered.size).also { out -> ordered.forEachIndexed { i, id -> out[order[i]] = id } }
                return Placed(ids, order, ranges)
            }
        }
    }

    private companion object {
        /**
         * The rows numbered from nought as an INTEGER: the driver reads it of the column's own buffer, a BIGINT's as a
         * boxed Long a row.
         */
        fun numbered(rowNumber: Field<Int>): Field<Int> = rowNumber.minus(1).cast(SQLDataType.INTEGER)

        /** The rows streamed at a time: memory, not meaning. */
        const val STREAMED = 50_000

        /** The column of a number's value in its row read: after its item's place and the number's. */
        const val VALUE_COLUMN = 3

        /**
         * The columns of an item's title, prediction and chance of interest in its row read: after its source and key.
         */
        const val TITLE_COLUMN = 3
        const val PREDICTION_COLUMN = 4
        const val INTEREST_COLUMN = 5

        /** A number of none: of an item not predicted. */
        const val NONE = Double.NaN

        /** The values of an item first made room for. */
        const val START = 8

        const val PLACE = "place"
        const val CODE = "code"

        private val EMPTY = IntArray(0)
    }
}
