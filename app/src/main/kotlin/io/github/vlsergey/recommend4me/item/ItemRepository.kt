package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.database.oneOf
import io.github.vlsergey.recommend4me.database.source.tables.references.ITEM
import io.github.vlsergey.recommend4me.database.source.tables.references.ITEM_AVAILABILITY as AVAILABILITY
import io.github.vlsergey.recommend4me.source.ItemHead
import io.github.vlsergey.recommend4me.source.SourceSchema
import io.github.vlsergey.recommend4me.source.StoredItem
import io.github.vlsergey.recommend4me.source.Unavailable
import io.github.vlsergey.recommend4me.source.Upserted
import io.github.vlsergey.recommend4me.worklist.WorkDatum
import java.time.Instant
import org.jooq.DSLContext
import org.jooq.Record
import org.jooq.impl.DSL

/** The ids bound to one query at most: a thousand in a list of a condition, memory and H2's plan, not meaning. */
internal const val ITEM_BATCH = 1000

/** The rows streamed from the database at a time: memory, not meaning. */
internal const val STREAMED_ROWS = 5000

/** The longest key of a facet's value the tables of the facets hold (`VARCHAR(500)`). */
internal const val VALUE_KEY_LENGTH = 500

/** The longest name of a facet's value the tables of the facets hold (`VARCHAR(1000)`). */
internal const val NAME_LENGTH = 1000

/**
 * The items of one source as its source database holds them: what every item has, its facets, numbers and texts, and
 * the dictionary of the facets' values — each held by its own part ([ItemFacets], [FacetDictionary],
 * [FacetValueRelations], [ItemValueKeys], [ItemNumbers], [ItemTexts], [ItemKeyList]), this one by the items' heads; the
 * facets the site gives one value of at most in columns of the items' rows ([ItemFacetColumns]). [changed] is told of
 * every item whose searchable data was written, the item's date ([ItemChanges]) set as it is; [textsChanged] of every
 * item whose title or texts were, dated as texts ([WorkDatum.ITEM_TEXT_FIELDS]), not as its other fields.
 */
class ItemRepository
private constructor(
    private val db: DSLContext,
    private val changed: (Collection<Long>) -> Unit,
    private val textsChanged: (Collection<Long>) -> Unit,
    dictionary: FacetDictionary,
    texts: Collection<String>,
    columns: ItemFacetColumns,
    told: ToldFacets,
) :
    FacetDictionary by dictionary,
    FacetValueRelations by FacetValueRelationRepository(db, dictionary),
    ItemFacets by ItemFacetRepository(db, changed, dictionary, columns, told),
    ItemValueKeys by ItemValueKeyRepository(db, changed, columns),
    ItemNumbers by ItemNumberRepository(db, changed),
    ItemKeyList by ItemKeyRepository(db),
    ItemTexts by ItemTextRepository(db, textsChanged, texts),
    ItemSiteIds by ItemSiteIdRepository(db),
    ItemMeasures by ItemMeasureRepository(db, texts, columns) {

    /**
     * Of the source whose works have the texts of the keys [texts] ([SiteTexts.keysOf]) and the facets of one value of
     * the keys [singleFacets] ([SingleFacets.keysOf]); the facets of the [schema] — the source's and its layer's — the
     * site does not keep read of what it keeps ([ToldFacets]).
     */
    constructor(
        db: DSLContext,
        texts: Collection<String>,
        singleFacets: Collection<String>,
        schema: SourceSchema,
        changed: (Collection<Long>) -> Unit,
    ) : this(
        db,
        { ids ->
            ItemChanges(db).changed(ids, WorkDatum.ITEM_OTHER_FIELDS, Instant.now())
            changed(ids)
        },
        { ids ->
            ItemChanges(db).changed(ids, WorkDatum.ITEM_TEXT_FIELDS, Instant.now())
            changed(ids)
        },
        FacetDictionaryRepository(db),
        texts,
        ItemFacetColumns(db, singleFacets),
        ToldFacets(schema),
    )

    /**
     * Creates or updates the item the site names [item] by its id: its number — a new item is given one — and whether
     * it is new or its version changed.
     */
    fun upsert(item: ItemHead, now: Instant): Upserted {
        val (changedVersion, retitled, id) =
            db.transactionResult { c ->
                val tx = DSL.using(c)
                val known =
                    tx.select(ITEM.VERSION, ITEM.TITLE, ITEM.URL, ITEM.UPDATED_AT, ITEM.INTERNAL_ID)
                        .from(ITEM)
                        .where(ITEM.SITE_ID.eq(item.siteId))
                        .fetchOne()
                val updatedAt = item.updatedAt ?: known?.value4() ?: now
                val number =
                    known?.value5()
                        ?: tx.insertInto(ITEM)
                            .set(ITEM.SITE_ID, item.siteId)
                            .set(ITEM.URL, item.url)
                            .set(ITEM.TITLE, item.title)
                            .set(ITEM.VERSION, item.version)
                            .set(ITEM.UPDATED_AT, updatedAt)
                            .set(ITEM.FIRST_SEEN_AT, now)
                            .set(ITEM.CHANGED_AT, now)
                            .set(ITEM.DATA_AT, now)
                            .returningResult(ITEM.INTERNAL_ID)
                            .fetchOne()!!
                            .value1()!!
                if (
                    known != null &&
                        headChanged(known.value1(), known.value2(), known.value3(), known.value4(), item, updatedAt)
                ) {
                    tx.update(ITEM)
                        .set(ITEM.URL, item.url)
                        .set(ITEM.TITLE, item.title)
                        .set(ITEM.VERSION, item.version)
                        .set(ITEM.UPDATED_AT, updatedAt)
                        .set(ITEM.CHANGED_AT, now)
                        .set(ITEM.DATA_AT, now)
                        .where(ITEM.INTERNAL_ID.eq(number))
                        .execute()
                }
                Triple(known?.value1() != item.version, known == null || known.value2() != item.title, number)
            }
        // Told once it is kept: a reader of the change finds it. The title is a text of the item's: of a new item too
        if (retitled) textsChanged(listOf(id))
        return Upserted(id, changedVersion)
    }

    /** The site's last answer about this page. No content changed and no index or model needs refreshing. */
    fun availability(itemId: Long, reason: Unavailable?, checkedAt: Instant) {
        db.insertInto(AVAILABILITY)
            .set(AVAILABILITY.ITEM_ID, itemId)
            .set(AVAILABILITY.REASON, reason?.name)
            .set(AVAILABILITY.CHECKED_AT, checkedAt)
            .onDuplicateKeyUpdate()
            .set(AVAILABILITY.REASON, reason?.name)
            .set(AVAILABILITY.CHECKED_AT, checkedAt)
            .where(AVAILABILITY.CHECKED_AT.lt(checkedAt))
            .execute()
    }

    private fun headsQuery() =
        db.select(HEAD).from(ITEM).leftJoin(AVAILABILITY).on(AVAILABILITY.ITEM_ID.eq(ITEM.INTERNAL_ID))

    /** The item numbered [id] by the application, as the site says it. */
    fun find(id: Long): StoredItem? = headsQuery().where(ITEM.INTERNAL_ID.eq(id)).fetchOne(::head)

    /** The items [ids], by the application's numbers of them, in one query per thousand. */
    fun heads(ids: Collection<Long>): Map<Long, StoredItem> {
        val out = HashMap<Long, StoredItem>()
        ids.distinct().chunked(ITEM_BATCH).forEach { chunk ->
            headsQuery().where(ITEM.INTERNAL_ID.oneOf(chunk)).fetch {
                out[it.get(ITEM.INTERNAL_ID)!!] = head(it)
            }
        }
        return out
    }

    fun count(): Int = db.fetchCount(ITEM)

    fun exists(id: Long): Boolean = db.fetchExists(ITEM, ITEM.INTERNAL_ID.eq(id))

    /**
     * The item removed from the library: everything the source database holds of it — its values, texts, pictures,
     * parts and every vector of them go with it; the pages kept of it went before it, with their HTML
     * ([io.github.vlsergey.recommend4me.capture.CapturedPageRepository.forget]). Nothing tells it was there: seen on
     * the site again, it is a work never seen.
     */
    fun remove(itemId: Long) = db.transaction { c ->
        val tx = DSL.using(c)
        tx.deleteFrom(AVAILABILITY).where(AVAILABILITY.ITEM_ID.eq(itemId)).execute()
        tx.deleteFrom(ITEM).where(ITEM.INTERNAL_ID.eq(itemId)).execute()
    }

    fun latestUpdate(): Instant? = db.select(DSL.max(ITEM.UPDATED_AT)).from(ITEM).fetchOne()?.value1()

    companion object {
        /** The heads streamed from the database at a time: memory, not meaning. */
        private const val HEADS_STREAMED = 2000

        private val HEAD =
            listOf(
                ITEM.INTERNAL_ID,
                ITEM.SITE_ID,
                ITEM.URL,
                ITEM.TITLE,
                ITEM.VERSION,
                ITEM.UPDATED_AT,
                ITEM.FIRST_SEEN_AT,
                AVAILABILITY.REASON,
            )

        /** The head of the item of the row [r] as the site says it. */
        private fun head(r: Record) =
            StoredItem(
                id = r.get(ITEM.INTERNAL_ID)!!,
                siteId = r.get(ITEM.SITE_ID)!!,
                url = r.get(ITEM.URL)!!,
                title = r.get(ITEM.TITLE)!!,
                version = r.get(ITEM.VERSION)!!,
                updatedAt = r.get(ITEM.UPDATED_AT)!!,
                firstSeenAt = r.get(ITEM.FIRST_SEEN_AT)!!,
                unavailable = r.get(AVAILABILITY.REASON)?.let(Unavailable::valueOf),
            )

        /**
         * Whether the head kept — its [version], [title], [url] and [updatedAt] — differs from the [item] read, updated
         * at [itemUpdatedAt].
         */
        private fun headChanged(
            version: String?,
            title: String?,
            url: String?,
            updatedAt: Instant?,
            item: ItemHead,
            itemUpdatedAt: Instant,
        ): Boolean = version != item.version || title != item.title || url != item.url || updatedAt != itemUpdatedAt
    }
}
