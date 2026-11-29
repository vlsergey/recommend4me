package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.FANDOM
import org.jooq.DSLContext

/**
 * THE NAMES THE UNIVERSES ARE SHOWN BY, AS KEPT, in the dictionaries ([db]): worked out in the queue
 * ([FandomShownNames]) of those of none — every change of what names a universe forgets its name shown.
 */
class FandomShowing(private val db: DSLContext) {

    /** The universes of no name shown: of a change since their name was worked out, chosen in the database. */
    fun unnamed(): List<Long> =
        db.select(FANDOM.ID).from(FANDOM).where(FANDOM.SHOWN_NAME.isNull).fetch { it.value1()!! }

    /** The names the universes [names] are shown by, kept: by id. */
    fun keep(names: Map<Long, String>) {
        if (names.isEmpty()) return
        db.batch(
                names.map { (id, name) ->
                    db.update(FANDOM)
                        .set(FANDOM.SHOWN_NAME, name.take(FandomRepository.NAME_WIDTH))
                        .where(FANDOM.ID.eq(id))
                }
            )
            .execute()
    }
}
