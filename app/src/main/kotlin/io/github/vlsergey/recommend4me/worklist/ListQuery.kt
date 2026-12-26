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

/** The filter of a list, shared by the page and its independent count. */
class ListSelection(
    val view: ItemView,
    val choices: List<FacetChoice>,
    val sources: Set<String>?,
    val ranges: List<NumberRange>,
)

/** The order of a page, with the ranks of a text search or the surprise of graded works when requested. */
class ListOrder(
    val order: ItemOrder,
    val sortNumber: String?,
    val relevance: Map<ItemKey, Int>?,
    val surprise: Map<ItemKey, Double>,
)

/** Only a text search already has the [total]. The cursor always advances over site items before grouping. */
class ListPage(val cards: Map<ItemKey, String>, val nextOffset: Int?, val total: Int? = null)

internal object ListQuery {

    /** How many items match, before grouping by work. The page never needs this query. */
    fun count(index: ListIndex, type: TypeStore, selection: ListSelection, matches: List<ItemKey>?): Int =
        index.searching { db ->
            val where = condition(type, selection)
            fun count(filter: Condition) = db.selectCount().from(ITEM).where(filter).fetchSingle().value1()
            when {
                matches == null -> count(where)
                matches.isEmpty() -> 0
                else -> ListAmong.of(db, matches.map { it.toString() }) { count(where.and(ListIndex.AMONG)) }
            }
        }

    /** Look one item ahead. The extra item belongs to the next page, even if it repeats a work on this one. */
    fun page(
        index: ListIndex,
        type: TypeStore,
        selection: ListSelection,
        asked: ListOrder,
        offset: Int,
        limit: Int,
    ): ListPage = index.searching { db ->
        val where = condition(type, selection)
        val start = offset.coerceAtLeast(0)
        if (asked.relevance != null) return@searching byRelevance(db, where, asked.relevance, start, limit)
        val items = sorted(db, where, asked, start, limit + 1)
        val next = if (items.size > limit) start + limit else null
        ListPage(ListWorks.cards(db, items.take(limit), where), next)
    }

    /** The database cuts the page for every order, including the surprise of the graded works. */
    private fun sorted(
        db: DSLContext,
        where: Condition,
        asked: ListOrder,
        offset: Int,
        limit: Int,
    ): List<ListEntry> {
        val number = asked.sortNumber?.takeIf { asked.order == ItemOrder.NUMBER }
        val n = ITEM_NUMBER.`as`("sorted_by")
        val scores =
            asked.surprise
                .takeIf { it.isNotEmpty() }
                ?.let { values ->
                    val rows = values.map { (key, score) -> DSL.row(DSL.inline(key.toString()), DSL.inline(score)) }
                    DSL.values(*rows.toTypedArray()).`as`("surprises", "item_key", "score")
                }
        val from =
            when {
                number != null -> ITEM.leftJoin(n).on(n.ITEM_KEY.eq(ITEM.ITEM_KEY), n.NUMBER_ID.eq(number))
                scores != null ->
                    ITEM.leftJoin(scores)
                        .on(ITEM.GRADED.isTrue, ITEM.ITEM_KEY.eq(scores.field("item_key", String::class.java)))
                else -> ITEM
            }
        val value = if (number != null) n.CONTENT else scores?.field("score", Double::class.java)
        return db.select(ITEM.ITEM_KEY, ITEM.WORK, ITEM.WORK_RANK)
            .from(from)
            .where(where)
            .orderBy(sort(asked.order, value))
            .offset(offset)
            .limit(limit)
            .fetch { ListEntry(ItemKey.parse(it.value1()!!), it.value2()!!, it.value3()!!) }
    }

    /** A search already knows every match. Show a work with its best match even across a page boundary. */
    private fun byRelevance(
        db: DSLContext,
        where: Condition,
        relevance: Map<ItemKey, Int>,
        offset: Int,
        limit: Int,
    ): ListPage {
        if (relevance.isEmpty()) return ListPage(emptyMap(), null, 0)
        val found =
            ListAmong.of(db, relevance.keys.map { it.toString() }) {
                db.select(ITEM.ITEM_KEY, ITEM.WORK).from(ITEM).where(where.and(ListIndex.AMONG)).fetch {
                    ItemKey.parse(it.value1()!!) to it.value2()!!
                }
            }
        val ranked = found.sortedBy { relevance.getValue(it.first) }
        val best = ranked.distinctBy { it.second }.associate { (key, work) -> work to key }
        val slice = ranked.drop(offset).take(limit)
        val next = (offset + slice.size).takeIf { it < ranked.size }
        return ListPage(slice.associate { (_, work) -> best.getValue(work) to work }, next, ranked.size)
    }

    /** The order of the list asked, the newest update first among the equal, a value of none last. */
    internal fun sort(order: ItemOrder, number: Field<Double?>?): List<SortField<*>> {
        val updated = ITEM.UPDATED.desc()
        val key = ITEM.ITEM_KEY.asc()
        return when (order) {
            ItemOrder.SCORE -> listOf(down(ITEM.EXPECTED)) + predictions(ITEM.PREDICTION, ITEM.INTEREST)
            ItemOrder.INTEREST -> predictions(ITEM.INTEREST, ITEM.PREDICTION)
            ItemOrder.GRADE -> predictions(ITEM.PREDICTION, ITEM.INTEREST)
            ItemOrder.ADDED -> listOf(ITEM.ADDED.desc(), updated, key)
            ItemOrder.NUMBER -> listOfNotNull(number?.let(::down), updated, key)
            ItemOrder.SURPRISE -> listOfNotNull(ITEM.GRADED.desc(), number?.let(::down), updated, key)
            ItemOrder.UPDATED -> listOf(updated, key)
        }
    }

    /** Break ties the same way when refreshing the top predictions and when showing the list. */
    internal fun predictions(first: Field<Double?>, second: Field<Double?>): List<SortField<*>> =
        listOf(down(first), down(second), ITEM.UPDATED.desc(), ITEM.ITEM_KEY.asc())

    /** A value of the list's, the greatest first, one of none last. */
    private fun down(field: Field<Double?>) = field.desc().nullsLast()

    /**
     * The filters of [asked] as one condition: the view, the sources, every filter facet and every range of a number —
     * a source that has no such facet or number not limited by it.
     */
    private fun condition(type: TypeStore, asked: ListSelection): Condition {
        val all = ArrayList<Condition>()
        when (asked.view) {
            ItemView.RATED -> all += ITEM.GRADED.isTrue
            // Without a site date the first sighting stands in for it. Linking a new copy is not an update.
            ItemView.UPDATED_AFTER_RATING -> all += ITEM.UPDATED.gt(ITEM.RATED_AT).and(ITEM.UPDATED.ne(ITEM.ADDED))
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
