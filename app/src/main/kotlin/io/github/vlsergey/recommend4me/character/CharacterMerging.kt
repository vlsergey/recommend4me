package io.github.vlsergey.recommend4me.character

import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.NORMALIZED_CHARACTER
import io.github.vlsergey.recommend4me.database.oneOf
import org.jooq.DSLContext

/**
 * A CHARACTER MERGED INTO ANOTHER, BOTH KEPT (owner, 2026-12-10: "the absorbed character keeps its own answers, but
 * goes to the training of the models with the number of the main one"): a relation of two normalized characters, the
 * absorbed one keeping its number, its entries and the answers given on it, marked as merged into its main one
 * (`normalized_character.merged_into`). Whatever reads the works' characters for the models, the card and the list
 * reads an absorbed character as its main one ([CharacterMains]); parted again, it is what it was. No chain: a main
 * character is merged into none — one merged into an absorbed character is merged into that one's main, and the
 * characters merged into one merged away go with it. Read by the keys asked alone; written within the transaction [db]
 * is of, when it is one.
 */
class CharacterMerging(private val db: DSLContext) {

    /** Of the characters [ids], by their numbers, those merged into another: each to its main one. */
    fun mainsOf(ids: Collection<Long>): Map<Long, Long> {
        val n = NORMALIZED_CHARACTER
        return ids.distinct()
            .chunked(BATCH)
            .flatMap { chunk ->
                db.select(n.ID, n.MERGED_INTO).from(n).where(n.ID.oneOf(chunk), n.MERGED_INTO.isNotNull).fetch {
                    it.value1()!! to it.value2()!!
                }
            }
            .toMap()
    }

    /** Of the characters [ids], by their numbers, those some character is merged into: each to them, by number. */
    fun absorbedOf(ids: Collection<Long>): Map<Long, List<Long>> {
        val n = NORMALIZED_CHARACTER
        return ids.distinct()
            .chunked(BATCH)
            .flatMap { chunk ->
                db.select(n.MERGED_INTO, n.ID).from(n).where(n.MERGED_INTO.oneOf(chunk)).fetch {
                    it.value1()!! to it.value2()!!
                }
            }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, ids) -> ids.sorted() }
    }

    /**
     * The character the [character] would be merged into, asked to be merged into [asked]: that one, or the one it is
     * merged into itself. Refused ([SameCharacterException]) of a character it would be merged into itself so; null of
     * a number of no character.
     */
    fun mainFor(character: Long, asked: Long): Long? {
        val n = NORMALIZED_CHARACTER
        val rows =
            db.select(n.ID, n.MERGED_INTO).from(n).where(n.ID.`in`(character, asked)).fetchMap(n.ID, n.MERGED_INTO)
        if (character !in rows || asked !in rows) return null
        val main = rows[asked] ?: asked
        if (main == character) throw SameCharacterException(character, asked)
        return main
    }

    /**
     * The [character] merged into [main], its main one — none merged into another ([mainFor]) —, the characters merged
     * into it merged into [main] with it. The characters merged into [main] so, the [character] first.
     */
    fun merge(character: Long, main: Long): List<Long> {
        val n = NORMALIZED_CHARACTER
        val carried = absorbedOf(listOf(character))[character].orEmpty()
        db.update(n).set(n.MERGED_INTO, main).where(n.ID.oneOf(carried + character)).execute()
        return listOf(character) + carried
    }

    /** The [character] parted from the one it is merged into, a character of its own again: that one; null of none. */
    fun split(character: Long): Long? {
        val main = mainsOf(listOf(character))[character] ?: return null
        val n = NORMALIZED_CHARACTER
        db.update(n).setNull(n.MERGED_INTO).where(n.ID.eq(character)).execute()
        return main
    }

    /**
     * The characters [gone] about to be no more: those merged into any of them characters of their own again — the key
     * of the relation refuses the delete of a main one.
     */
    fun released(gone: Collection<Long>) {
        val n = NORMALIZED_CHARACTER
        gone.distinct().chunked(BATCH).forEach { chunk ->
            db.update(n).setNull(n.MERGED_INTO).where(n.MERGED_INTO.oneOf(chunk)).execute()
        }
    }

    private companion object {
        /** The keys one query asks for at most: the length of its list, not a meaning. */
        const val BATCH = 1000
    }
}

/** The character [character] asked to be merged into [asked], which is it or merged into it. */
class SameCharacterException(character: Long, asked: Long) :
    IllegalArgumentException("The character $character is merged into $asked or is it: it is merged into itself")
