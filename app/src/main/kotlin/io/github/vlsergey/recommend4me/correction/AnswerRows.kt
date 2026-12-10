package io.github.vlsergey.recommend4me.correction

import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.WORK_FACET_CORRECTION
import java.time.Instant
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * THE ROWS OF THE USER'S ANSWERS ON THE VALUES OF A NORMALIZED WORK'S FACETS, written and taken back by the value's
 * key, with the marks of a character standing on an answer. What a key may be of a facet is the
 * [CorrectionRepository]'s to say.
 */
internal class AnswerRows(private val db: DSLContext) {

    /**
     * The answer [added] on the value [key] of the [facet] of the [work], given by [saidBy]: in place of the one there.
     * A value said not the work's carries no marks of a character any more.
     */
    fun write(work: Long, facet: String, key: String, added: Boolean, name: String?, now: Instant, saidBy: String?) {
        val f = WORK_FACET_CORRECTION
        val stored = key.take(KEY_WIDTH)
        db.transaction { c ->
            val tx = DSL.using(c)
            if (!added) CharacterMarks.dropOf(tx, work, facet, stored)
            tx.insertInto(f)
                .set(f.WORK, work)
                .set(f.FACET, facet)
                .set(f.VALUE_KEY, stored)
                .set(f.ADDED, added)
                .set(f.NAME, name?.take(NAME_WIDTH))
                .set(f.CORRECTED_AT, now)
                .set(f.SAID_BY, saidBy)
                .onDuplicateKeyUpdate()
                .set(f.ADDED, added)
                .set(f.NAME, name?.take(NAME_WIDTH))
                .set(f.CORRECTED_AT, now)
                .set(f.SAID_BY, saidBy)
                .execute()
        }
    }

    /**
     * The answer on the value [key] of the [facet] of the [work] taken back, with the marks of a character standing on
     * it.
     */
    fun unset(work: Long, facet: String, key: String) {
        val f = WORK_FACET_CORRECTION
        db.transaction { c ->
            val tx = DSL.using(c)
            CharacterMarks.dropOf(tx, work, facet, key)
            tx.deleteFrom(f).where(f.WORK.eq(work), f.FACET.eq(facet), f.VALUE_KEY.eq(key)).execute()
        }
    }

    private companion object {
        /** The width of the column of a value's key (VARCHAR(500)): a longer one is cut. */
        const val KEY_WIDTH = 500

        /** The width of the column of the name the user gave a value (VARCHAR(1000)): a longer one is cut. */
        const val NAME_WIDTH = 1000
    }
}
