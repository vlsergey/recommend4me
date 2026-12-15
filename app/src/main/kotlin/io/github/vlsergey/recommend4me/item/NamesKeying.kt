package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.database.WholeKeys
import io.github.vlsergey.recommend4me.database.source.tables.references.FACET_VALUE
import java.time.Instant
import org.jooq.DSLContext

/**
 * THE SITE'S OWN KEYS WHOSE NAMES WORKS STILL HAVE BY THE NAME ALONE, WAITING TO BE KEYED ([NamedValues]; owner,
 * 2026-12-15: "task arguments are not allowed"): a key of the site's dictionary keeps when an item written told it
 * while a work had its name alone, and when the works of the name were keyed, and waits between the two.
 */
class NamesKeying(private val db: DSLContext) {

    /** The [keys] of the facet told [at]: works have their names alone. */
    fun told(facet: String, keys: Collection<String>, at: Instant) {
        if (keys.isEmpty()) return
        db.update(FACET_VALUE)
            .set(FACET_VALUE.NAME_TOLD_AT, at)
            .where(WholeKeys.of(FACET_VALUE.FACET, FACET_VALUE.VALUE_KEY, facet, keys))
            .execute()
    }

    /** The keys of the facet waiting, the one waiting longest first, [limit] at most. */
    fun waiting(facet: String, limit: Int): List<String> =
        db.select(FACET_VALUE.VALUE_KEY)
            .from(FACET_VALUE)
            .where(FACET_VALUE.FACET.eq(facet), FACET_VALUE.NAME_KEYING_WAITS.isNotNull)
            .orderBy(FACET_VALUE.NAME_KEYING_WAITS.asc())
            .limit(limit)
            .fetch { it.value1()!! }

    /** The works of the names of the [keys] of the facet keyed of what they were [at]. */
    fun keyed(facet: String, keys: Collection<String>, at: Instant) {
        if (keys.isEmpty()) return
        db.update(FACET_VALUE)
            .set(FACET_VALUE.NAME_KEYED_AT, at)
            .where(WholeKeys.of(FACET_VALUE.FACET, FACET_VALUE.VALUE_KEY, facet, keys))
            .execute()
    }
}
