package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.FANDOM_SITE
import io.github.vlsergey.recommend4me.database.pairsOneOf
import java.time.Instant
import org.jooq.DSLContext

/**
 * THE COUNTING OF THE WORKS OF THE SITES' FANDOMS BY THEIR DATES, in the user's dictionaries ([db]): of every site's
 * fandom when the works naming it changed and when they were last counted ([FandomSiteWorks]), a fandom waiting between
 * the two (owner, 2026-12-15: "task arguments are not allowed").
 */
class FandomSiteCounting(private val db: DSLContext) {

    /**
     * The works naming the sites' fandoms [sites] changed [at]: to be counted again. Those not bound are no row of
     * here, and nothing.
     */
    fun worksChanged(sites: Collection<SiteFandomRef>, at: Instant) =
        sites.distinct().chunked(BATCH).forEach { chunk ->
            db.update(FANDOM_SITE)
                .set(FANDOM_SITE.WORKS_CHANGED_AT, at)
                .where(pairsOneOf(FANDOM_SITE.SOURCE, FANDOM_SITE.SITE_KEY, chunk.map { it.source to it.key }))
                .execute()
        }

    /**
     * The sites' fandoms waiting to have their works counted — never counted since they were bound, or their works
     * changed after — the one waiting longest first, [limit] at most.
     */
    fun countingWaits(limit: Int): List<SiteFandomRef> =
        db.select(FANDOM_SITE.SOURCE, FANDOM_SITE.SITE_KEY)
            .from(FANDOM_SITE)
            .where(FANDOM_SITE.COUNTING_WAITS.isNotNull)
            .orderBy(FANDOM_SITE.COUNTING_WAITS.asc())
            .limit(limit)
            .fetch { SiteFandomRef(it.value1()!!, it.value2()!!) }

    /** The works of the sites' fandoms [counted] kept, by each, counted of what they were [at]. */
    fun keepWorks(counted: Map<SiteFandomRef, Int>, at: Instant) {
        if (counted.isEmpty()) return
        db.batch(
                counted.map { (site, works) ->
                    db.update(FANDOM_SITE)
                        .set(FANDOM_SITE.WORKS, works)
                        .set(FANDOM_SITE.WORKS_COUNTED_AT, at)
                        .where(FANDOM_SITE.SOURCE.eq(site.source), FANDOM_SITE.SITE_KEY.eq(site.key))
                }
            )
            .execute()
    }

    private companion object {
        /** The keys written by one statement: the length of a query's list, not a meaning. */
        const val BATCH = 1000
    }
}
