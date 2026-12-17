package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM
import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM_NUMBER
import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM_VALUE
import io.github.vlsergey.recommend4me.item.FacetChoice
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.item.ItemOrder
import io.github.vlsergey.recommend4me.item.ItemView
import io.github.vlsergey.recommend4me.item.NumberRange
import io.github.vlsergey.recommend4me.model.FeatureNames
import io.github.vlsergey.recommend4me.source.TypeStore
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.SortField
import org.jooq.impl.DSL

/**
 * What the list is asked for: the [view] and the [order] — by the number [sortNumber] of an order by a number — the
 * works a search found in the order it found them ([relevance]) when searched, the [choices] of the filter facets, the
 * [sources], the [ranges] of the numbers, and of an order by the surprise how far the model that had not seen a graded
 * work puts it from its grade ([surprise], by item).
 */
class ListAsked(
    val view: ItemView,
    val order: ItemOrder,
    val sortNumber: String?,
    val relevance: Map<ItemKey, Int>?,
    val choices: List<FacetChoice>,
    val sources: Set<String>?,
    val ranges: List<NumberRange>,
    val surprise: Map<ItemKey, Double> = emptyMap(),
)

/** [cards] maps each displayed item to its work, in page order. Offsets count the items before grouping. */
class ListPage(val total: Int, offset: Int, read: Int, val cards: Map<ItemKey, String>) {
    val nextOffset = (offset + read).takeIf { read > 0 && it < total }
}

/**
 * Count and page the matching items in the same snapshot. Only then group the page by work ([ListWorks]). The client
 * keeps the first occurrence of a work across pages.
 */
internal object ListQuery {

    /** Up to [limit] items from [offset] of what is [asked], of the content type [type]. */
    fun page(index: ListIndex, type: TypeStore, asked: ListAsked, offset: Int, limit: Int): ListPage =
        index.searching { db ->
            val where = condition(type, asked)
            val start = offset.coerceAtLeast(0)
            if (asked.relevance != null) return@searching byRelevance(db, where, asked.relevance, start, limit)
            val (total, items) =
                if (asked.order == ItemOrder.SURPRISE) bySurprise(db, where, asked.surprise, start, limit)
                else sorted(db, where, asked, start, limit)
            ListPage(total, start, items.size, ListWorks.cards(db, items, where))
        }

    /** The sorted slice of matching items, counted before collapsing repeated works. */
    private fun sorted(
        db: DSLContext,
        where: Condition,
        asked: ListAsked,
        offset: Int,
        limit: Int,
    ): Pair<Int, List<ListEntry>> {
        val total = db.selectCount().from(ITEM).where(where).fetchOne(0, Int::class.java) ?: 0
        val number = asked.sortNumber?.takeIf { asked.order == ItemOrder.NUMBER }
        val n = ITEM_NUMBER.`as`("sorted_by")
        val from =
            if (number == null) ITEM else ITEM.leftJoin(n).on(n.ITEM_KEY.eq(ITEM.ITEM_KEY), n.NUMBER_ID.eq(number))
        val keys =
            db.select(ITEM.ITEM_KEY, ITEM.WORK, ITEM.WORK_RANK)
                .from(from)
                .where(where)
                .orderBy(sort(asked.order, n.CONTENT.takeIf { number != null }))
                .offset(offset)
                .limit(limit)
                .fetch { ListEntry(ItemKey.parse(it.value1()!!), it.value2()!!, it.value3()!!) }
        return total to keys
    }

    /** A search already knows every match. Show a work with its best match even across a page boundary. */
    private fun byRelevance(
        db: DSLContext,
        where: Condition,
        relevance: Map<ItemKey, Int>,
        offset: Int,
        limit: Int,
    ): ListPage {
        if (relevance.isEmpty()) return ListPage(0, offset, 0, emptyMap())
        val found =
            ListAmong.of(db, relevance.keys.map { it.toString() }) {
                db.select(ITEM.ITEM_KEY, ITEM.WORK).from(ITEM).where(where.and(ListIndex.AMONG)).fetch {
                    ItemKey.parse(it.value1()!!) to it.value2()!!
                }
            }
        val ranked = found.sortedBy { relevance.getValue(it.first) }
        val best = ranked.distinctBy { it.second }.associate { (key, work) -> work to key }
        val slice = ranked.drop(offset).take(limit)
        return ListPage(ranked.size, offset, slice.size, slice.associate { (_, work) -> best.getValue(work) to work })
    }

    /**
     * By the surprise: the graded works first, the most surprising first — a graded work the model put where its grade
     * stands after them, the newest update first —, then every other, the newest update first.
     */
    private fun bySurprise(
        db: DSLContext,
        where: Condition,
        surprise: Map<ItemKey, Double>,
        offset: Int,
        limit: Int,
    ): Pair<Int, List<ListEntry>> {
        val byUpdate = ListAsked(ItemView.ALL, ItemOrder.UPDATED, null, null, emptyList(), null, emptyList())
        val gradedWhere = where.and(ITEM.GRADED.isTrue)
        val graded = db.selectCount().from(ITEM).where(gradedWhere).fetchOne(0, Int::class.java) ?: 0
        val first =
            if (graded == 0) emptyList()
            else
                sorted(db, gradedWhere, byUpdate, 0, graded).second.sortedByDescending {
                    surprise[it.key] ?: Double.NEGATIVE_INFINITY
                }
        val fromFirst = first.drop(offset).take(limit)
        val (others, rest) =
            sorted(
                db,
                where.and(ITEM.GRADED.isFalse),
                byUpdate,
                (offset - first.size).coerceAtLeast(0),
                (limit - fromFirst.size).coerceAtLeast(1),
            )
        val keys = fromFirst + if (fromFirst.size < limit) rest else emptyList()
        return first.size + others to keys
    }

    /** The order of the list asked, the newest update first among the equal, a value of none last. */
    internal fun sort(order: ItemOrder, number: Field<Double?>?): List<SortField<*>> {
        val updated = ITEM.UPDATED.desc()
        val key = ITEM.ITEM_KEY.asc()
        return when (order) {
            ItemOrder.SCORE -> listOf(down(ITEM.EXPECTED), down(ITEM.PREDICTION), updated, key)
            ItemOrder.INTEREST -> listOf(down(ITEM.INTEREST), down(ITEM.PREDICTION), updated, key)
            ItemOrder.GRADE -> listOf(down(ITEM.PREDICTION), down(ITEM.INTEREST), updated, key)
            ItemOrder.ADDED -> listOf(ITEM.ADDED.desc(), updated, key)
            ItemOrder.NUMBER -> listOfNotNull(number?.let(::down), updated, key)
            ItemOrder.UPDATED,
            ItemOrder.SURPRISE -> listOf(updated, key)
        }
    }

    /** A value of the list's, the greatest first, one of none last. */
    private fun down(field: Field<Double?>) = field.desc().nullsLast()

    /**
     * The filters of what is [asked] as one condition: the view, the sources, every filter facet and every range of a
     * number — a source that has no such facet or number not limited by it.
     */
    private fun condition(type: TypeStore, asked: ListAsked): Condition {
        val all = ArrayList<Condition>()
        when (asked.view) {
            ItemView.RATED -> all += ITEM.GRADED.isTrue
            ItemView.UNRATED -> all += ITEM.GRADED.isFalse
            ItemView.ALL -> Unit
        }
        asked.sources?.let { all += ITEM.SOURCE.`in`(it) }
        asked.choices.forEach { choice ->
            val having =
                type.sources
                    .filter { st ->
                        st.schema.facets.any { it.filter && FeatureNames.facetId(st.source, it) == choice.facet }
                    }
                    .map { it.id }
            if (having.isNotEmpty()) all += orElseOf(type, having, facetCondition(choice))
        }
        asked.ranges.forEach { range ->
            val having =
                type.sources
                    .filter { st -> st.schema.numbers.any { FeatureNames.numberId(st.source, it) == range.numberId } }
                    .map { it.id }
            val n = ITEM_NUMBER
            val within =
                ITEM.ITEM_KEY.`in`(
                    DSL.select(n.ITEM_KEY)
                        .from(n)
                        .where(
                            n.NUMBER_ID.eq(range.numberId),
                            n.CONTENT.between(
                                range.from ?: Double.NEGATIVE_INFINITY,
                                range.to ?: Double.POSITIVE_INFINITY,
                            ),
                        )
                )
            if (having.isNotEmpty()) all += orElseOf(type, having, within)
        }
        return DSL.and(all)
    }

    /** The [condition] of the sources [having] what it asks of, every item of another source passing it. */
    private fun orElseOf(type: TypeStore, having: List<String>, condition: Condition): Condition {
        val others = type.sources.map { it.id }.filter { it !in having }
        return if (others.isEmpty()) condition else condition.or(ITEM.SOURCE.`in`(others))
    }

    /**
     * The items a facet's [choice] lets ([FacetChoice.passes]): of the values of its scale's range, of those shown, or
     * of any value not hidden; an item of no value unless [FacetChoice.withoutHidden].
     */
    private fun facetCondition(choice: FacetChoice): Condition {
        val v = ITEM_VALUE
        val values = choice.range ?: choice.shown
        val having =
            when {
                values == null ->
                    ITEM.ITEM_KEY.`in`(
                        DSL.select(v.ITEM_KEY).from(v).where(v.FACET.eq(choice.facet), v.VALUE_KEY.notIn(choice.hidden))
                    )
                values.isEmpty() -> DSL.falseCondition()
                else ->
                    ITEM.ITEM_KEY.`in`(
                        DSL.select(v.ITEM_KEY).from(v).where(v.FACET.eq(choice.facet), v.VALUE_KEY.`in`(values))
                    )
            }
        if (choice.withoutHidden) return having
        return having.or(ITEM.ITEM_KEY.notIn(DSL.select(v.ITEM_KEY).from(v).where(v.FACET.eq(choice.facet))))
    }
}
