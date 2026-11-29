package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.database.source.tables.references.ITEM
import io.github.vlsergey.recommend4me.source.ItemNumbers
import org.jooq.DSLContext

/**
 * THE SITE'S IDS OF THE ITEMS AND THE APPLICATION'S NUMBERS OF THEM: a work is kept by the application's own number
 * (item.internal_id), every table of its data bound to it so, the site's id beside it (item.site_id) — a site that
 * changes the ids of its works changes that alone. A site's page names a work by the site's id: told here what number
 * it is kept by, and back.
 */
interface ItemSiteIds : ItemNumbers {
    /** The site's id of the item [id]; null of one no more there. */
    fun siteIdOf(id: Long): String?
}

/** The [ItemSiteIds] of the source database [db]. */
internal class ItemSiteIdRepository(private val db: DSLContext) : ItemSiteIds {

    override fun idOf(siteId: String): Long? =
        db.select(ITEM.INTERNAL_ID).from(ITEM).where(ITEM.SITE_ID.eq(siteId)).fetchOne()?.value1()

    override fun idsOf(siteIds: Collection<String>): Map<String, Long> {
        val out = HashMap<String, Long>()
        siteIds.distinct().chunked(ITEM_BATCH).forEach { chunk ->
            db.select(ITEM.SITE_ID, ITEM.INTERNAL_ID).from(ITEM).where(ITEM.SITE_ID.`in`(chunk)).fetch {
                out[it.value1()!!] = it.value2()!!
            }
        }
        return out
    }

    override fun siteIdsOf(ids: Collection<Long>): Map<Long, String> {
        val out = HashMap<Long, String>()
        ids.distinct().chunked(ITEM_BATCH).forEach { chunk ->
            db.select(ITEM.INTERNAL_ID, ITEM.SITE_ID).from(ITEM).where(ITEM.INTERNAL_ID.`in`(chunk)).fetch {
                out[it.value1()!!] = it.value2()!!
            }
        }
        return out
    }

    override fun siteIdOf(id: Long): String? =
        db.select(ITEM.SITE_ID).from(ITEM).where(ITEM.INTERNAL_ID.eq(id)).fetchOne()?.value1()
}
