package io.github.vlsergey.recommend4me.correction

import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.WORK_FACET_CORRECTION
import io.github.vlsergey.recommend4me.universe.CharacterMains
import java.time.Instant
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * THE ROWS OF THE USER'S ANSWERS ON THE VALUES OF A NORMALIZED WORK'S FACETS, written and taken back by the value's key
 * — of a character, the answer given on an entry merged into it standing for it (#158, [CharacterMains]) —, with the
 * marks of a character standing on an answer. What a key may be of a facet is the [CorrectionRepository]'s to say.
 */
internal class AnswerRows(private val db: DSLContext) {

    /** The character an entry merged into another is, as the answers are written. */
    private val mains = CharacterMains(db)

    /**
     * The answer [added] on the value [key] of the [facet] of the [work], given by [saidBy]: in place of the one there
     * — of a character, of the one given on an entry merged into it, where that stands. A value said not the work's
     * carries no marks of a character any more.
     */
    fun write(work: Long, facet: String, key: String, added: Boolean, name: String?, now: Instant, saidBy: String?) {
        val f = WORK_FACET_CORRECTION
        val stored = storedOf(work, facet, key).sortedBy { it != key }.firstOrNull() ?: key.take(KEY_WIDTH)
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
     * it — of a character, the answers given on the entries merged into it too: the work shows them as one.
     */
    fun unset(work: Long, facet: String, key: String) {
        val f = WORK_FACET_CORRECTION
        val stored = storedOf(work, facet, key) + key
        db.transaction { c ->
            val tx = DSL.using(c)
            stored.distinct().forEach { CharacterMarks.dropOf(tx, work, facet, it) }
            tx.deleteFrom(f).where(f.WORK.eq(work), f.FACET.eq(facet), f.VALUE_KEY.`in`(stored)).execute()
        }
    }

    /**
     * Of the answers on the [facet] of the [work], the values they were given on that count as [key]: itself, and of a
     * character those of the entries merged into it.
     */
    private fun storedOf(work: Long, facet: String, key: String): List<String> {
        val f = WORK_FACET_CORRECTION
        val given = db.select(f.VALUE_KEY).from(f).where(f.WORK.eq(work), f.FACET.eq(facet)).fetch { it.value1()!! }
        val mains = this.mains.of(facet, given)
        return given.filter { (mains[it] ?: it) == key }
    }

    private companion object {
        /** The width of the column of a value's key (VARCHAR(500)): a longer one is cut. */
        const val KEY_WIDTH = 500

        /** The width of the column of the name the user gave a value (VARCHAR(1000)): a longer one is cut. */
        const val NAME_WIDTH = 1000
    }
}
