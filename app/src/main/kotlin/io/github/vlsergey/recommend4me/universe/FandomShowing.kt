package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.FANDOM
import java.time.Instant
import org.jooq.DSLContext

/**
 * THE NAMES THE UNIVERSES ARE SHOWN BY, AS KEPT, in the dictionaries ([db]): worked out in the queue
 * ([FandomShownNames]) of those of none — every change of what names a universe forgets its name shown.
 */
class FandomShowing(private val db: DSLContext) {

    /**
     * The universes of no name shown after [after] in the order of their ids, [limit] of them at most: of a change
     * since their name was worked out, chosen in the database.
     */
    fun unnamed(after: Long, limit: Int): List<Long> =
        db.select(FANDOM.ID)
            .from(FANDOM)
            .where(FANDOM.SHOWN_NAME.isNull, FANDOM.ID.gt(after))
            .orderBy(FANDOM.ID)
            .limit(limit)
            .fetch { it.value1()!! }

    /**
     * The names the universes [names] are shown by, worked out of what was read since [read], kept: by id — but of a
     * universe of a change since, what names it changed under the reading: its name left to be worked out again.
     */
    fun keep(names: Map<Long, String>, read: Instant) {
        if (names.isEmpty()) return
        db.batch(
                names.map { (id, name) ->
                    db.update(FANDOM)
                        .set(FANDOM.SHOWN_NAME, name.take(FandomRepository.NAME_WIDTH))
                        .where(FANDOM.ID.eq(id), FANDOM.CHANGED_AT.isNull.or(FANDOM.CHANGED_AT.lt(read)))
                }
            )
            .execute()
    }
}
