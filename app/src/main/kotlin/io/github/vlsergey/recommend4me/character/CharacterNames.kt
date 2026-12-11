package io.github.vlsergey.recommend4me.character

import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.NORMALIZED_CHARACTER
import io.github.vlsergey.recommend4me.database.oneOf
import java.time.Instant
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * THE NAMES THE USER GIVES THE NORMALIZED CHARACTERS over the catalogues' ([CharacterEntries]), the character's own,
 * not an entry's: shown everywhere in their places, read in the works' texts as one more name of each; and a character
 * the user made up, of no entry, by the name typed; and one its catalogue lists no more, by the name it was shown by.
 * Read by the keys asked alone; written within the transaction [db] is of, when it is one.
 */
class CharacterNames(private val db: DSLContext) {

    /** The character the user names [name]: one of that name the user gave, any case; none of no such one. */
    fun namedByUser(name: String): Long? {
        val n = NORMALIZED_CHARACTER
        return db.select(DSL.min(n.ID))
            .from(n)
            .where(DSL.lower(n.NAME).eq(name.trim().lowercase()))
            .fetchOne()
            ?.value1()
    }

    /** A new character the user made up, of no entry, named [name]: its number. */
    fun madeUp(name: String, now: Instant): Long = CharacterEntries(db).made().also { setLocalName(it, name, now) }

    /** The names the user gave the characters [ids] over the catalogues', by their numbers: those named alone. */
    fun localNames(ids: Collection<Long>): Map<Long, String> {
        val n = NORMALIZED_CHARACTER
        return ids.distinct()
            .chunked(BATCH)
            .flatMap { chunk ->
                db.select(n.ID, n.NAME).from(n).where(n.ID.oneOf(chunk), n.NAME.isNotNull).fetch {
                    it.value1()!! to it.value2()!!
                }
            }
            .toMap()
    }

    /**
     * The characters of [names], by their numbers, named so where nothing names them yet: those their catalogue lists
     * no more, by the names they were shown by. One the user named keeps that name.
     */
    fun keepNames(names: Map<Long, String>, now: Instant) {
        val n = NORMALIZED_CHARACTER
        names.forEach { (id, name) ->
            db.update(n)
                .set(n.NAME, name.take(NAME_WIDTH))
                .set(n.NAMED_AT, now)
                .where(n.ID.eq(id), n.NAME.isNull)
                .execute()
        }
    }

    /** The name the user gives the character [id] over the catalogues'; null or blank takes it back. */
    fun setLocalName(id: Long, name: String?, now: Instant) {
        val n = NORMALIZED_CHARACTER
        val given = name?.trim()?.takeIf { it.isNotEmpty() }?.take(NAME_WIDTH)
        db.update(n).set(n.NAME, given).set(n.NAMED_AT, given?.let { now }).where(n.ID.eq(id)).execute()
    }

    private companion object {
        /** The keys one query asks for at most: the length of its list, not a meaning. */
        const val BATCH = 1000

        /** The width of the column of the name the user gives a character (VARCHAR(1000)): a longer one is cut. */
        const val NAME_WIDTH = 1000
    }
}
