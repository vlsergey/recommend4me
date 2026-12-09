package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.database.AskedKeys
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.SITE_TAG_FANDOM
import java.time.Instant
import org.jooq.DSLContext

/**
 * WHAT A SITE SAYS ITS TAGS ARE OF, in the user's dictionaries ([db]): of a site's tag the site's own fandoms, as its
 * page lists them — AO3's "Parent tags" (owner, 2026-12-09) — by the site's keys, kept whether the tag and the fandoms
 * are bound or not yet. A tag of the application is of the universes those fandoms are bound to, said by the site
 * ([TagSorts]): read so, never copied.
 */
class SiteTagFandoms(private val db: DSLContext) {

    /**
     * Of the site [source]'s tags, the fandoms each is of — every one, those kept before replaced, a tag given none of
     * none: whether any tag's changed.
     */
    fun set(source: String, fandoms: Map<String, Collection<String>>, now: Instant): Boolean {
        val f = SITE_TAG_FANDOM
        val asked = AskedKeys.texts(fandoms.keys)
        val kept =
            db.select(f.TAG, f.FANDOM)
                .from(asked.table)
                .join(f)
                .on(f.SOURCE.eq(source), f.TAG.eq(asked.key))
                .fetch()
                .groupBy({ it.value1()!! }, { it.value2()!! })
        val changed = fandoms.filter { (tag, its) -> its.toSet() != kept[tag].orEmpty().toSet() }
        if (changed.isEmpty()) return false
        db.transaction { c ->
            val tx = c.dsl()
            changed.forEach { (tag, its) ->
                tx.deleteFrom(f).where(f.SOURCE.eq(source), f.TAG.eq(tag)).execute()
                its.distinct().forEach { fandom ->
                    tx.insertInto(f)
                        .set(f.SOURCE, source)
                        .set(f.TAG, tag)
                        .set(f.FANDOM, fandom)
                        .set(f.SAID_AT, now)
                        .execute()
                }
            }
        }
        return true
    }
}
