package io.github.vlsergey.recommend4me.character

import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.FANDOM
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.NORMALIZED_CHARACTER
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.NORMALIZED_CHARACTER_UNIVERSE
import io.github.vlsergey.recommend4me.database.oneOf
import org.jooq.DSLContext
import org.jooq.impl.DSL

/** A character as the models read it: its number and every name it goes by. */
class NamedCharacter(val number: Long, val names: List<String>)

/**
 * THE NORMALIZED CHARACTERS OF THE NORMALIZED UNIVERSES AND EVERY NAME EACH GOES BY (owner, 2026-12-14: "the model
 * knows nothing of the catalogue; it knows the normalized characters; they are prepared already"): of every universe
 * whose characters are read, a row of every character of its entries, marked ignored when the user's word or its
 * classes leave it out — kept, not deleted, so a choice changed makes nothing anew —, and every name of a character in
 * its own column. Made of the catalogues' entries as they change, at once
 * ([UniverseCast][io.github.vlsergey.recommend4me.universe.UniverseCast]); read by the keys of the universes or of the
 * characters alone. Written within the transaction [db] is of, when it is one.
 */
class CharacterUniverses(private val db: DSLContext) {

    /** Of each of the [universes], its characters not ignored, with their names. */
    fun charactersOf(universes: Collection<Long>): Map<Long, List<NamedCharacter>> {
        val u = NORMALIZED_CHARACTER_UNIVERSE
        val n = NORMALIZED_CHARACTER
        val out = HashMap<Long, MutableList<NamedCharacter>>()
        universes.distinct().chunked(BATCH).forEach { chunk ->
            db.select(u.UNIVERSE, u.CHARACTER, n.NAMES)
                .from(u)
                .join(n)
                .on(n.ID.eq(u.CHARACTER))
                .where(u.UNIVERSE.oneOf(chunk), u.IGNORED.isFalse)
                .fetch {
                    out.getOrPut(it.value1()!!) { ArrayList() } +=
                        NamedCharacter(it.value2()!!, it.value3()?.filterNotNull().orEmpty())
                }
        }
        return out
    }

    /** The names of every one of the [characters] that has any, by its number. */
    fun namesOf(characters: Collection<Long>): Map<Long, List<String>> {
        val n = NORMALIZED_CHARACTER
        return characters
            .distinct()
            .chunked(BATCH)
            .flatMap { chunk ->
                db.select(n.ID, n.NAMES).from(n).where(n.ID.oneOf(chunk), n.NAMES.isNotNull).fetch {
                    it.value1()!! to it.value2()!!.filterNotNull()
                }
            }
            .toMap()
    }

    /** Of each of the [characters], the universes it has a row of, ignored or not. */
    fun universesOf(characters: Collection<Long>): Map<Long, Set<Long>> {
        val u = NORMALIZED_CHARACTER_UNIVERSE
        val out = HashMap<Long, MutableSet<Long>>()
        characters.distinct().chunked(BATCH).forEach { chunk ->
            db.select(u.CHARACTER, u.UNIVERSE).from(u).where(u.CHARACTER.oneOf(chunk)).fetch {
                out.getOrPut(it.value1()!!) { HashSet() } += it.value2()!!
            }
        }
        return out
    }

    /** Every character of the [universes], ignored or not. */
    fun everyOf(universes: Collection<Long>): Set<Long> {
        val u = NORMALIZED_CHARACTER_UNIVERSE
        return universes.distinct().chunked(BATCH).flatMapTo(HashSet()) { chunk ->
            db.select(u.CHARACTER).from(u).where(u.UNIVERSE.oneOf(chunk)).fetch { it.value1()!! }
        }
    }

    /**
     * The rows of the universes [made] — of each its characters, whether ignored — what they are now: the rows of a
     * universe written so far and not among them gone.
     */
    fun keep(made: Map<Long, Map<Long, Boolean>>) {
        if (made.isEmpty()) return
        val u = NORMALIZED_CHARACTER_UNIVERSE
        made.keys.chunked(BATCH).forEach { chunk -> db.deleteFrom(u).where(u.UNIVERSE.oneOf(chunk)).execute() }
        made
            .flatMap { (universe, characters) -> characters.map { (c, ignored) -> Triple(universe, c, ignored) } }
            .chunked(BATCH)
            .forEach { chunk ->
                db.batch(
                        chunk.map { (universe, c, ignored) ->
                            db.insertInto(u).set(u.UNIVERSE, universe).set(u.CHARACTER, c).set(u.IGNORED, ignored)
                        }
                    )
                    .execute()
            }
    }

    /** The names of the characters [named] written, by their numbers: none of a character of no name. */
    fun name(named: Map<Long, List<String>?>) {
        if (named.isEmpty()) return
        val n = NORMALIZED_CHARACTER
        named.entries.chunked(BATCH).forEach { chunk ->
            db.batch(
                    chunk.map { (id, names) ->
                        db.update(n).set(n.NAMES, names?.toTypedArray<String?>()).where(n.ID.eq(id))
                    }
                )
                .execute()
        }
    }

    /** The rows of the characters [gone] gone, before they are: no row is of a character that is no more. */
    fun dropCharacters(gone: Collection<Long>) {
        val u = NORMALIZED_CHARACTER_UNIVERSE
        gone.distinct().chunked(BATCH).forEach { chunk ->
            db.deleteFrom(u).where(u.CHARACTER.oneOf(chunk)).execute()
        }
    }

    /**
     * The rows of the character [from] merged into [into] made [into]'s — of a universe both are of, [into]'s kept —
     * before [from] is no more: the universes it was of are made anew as [into]'s.
     */
    fun moveCharacter(from: Long, into: Long) {
        val u = NORMALIZED_CHARACTER_UNIVERSE
        val other = NORMALIZED_CHARACTER_UNIVERSE.`as`("other")
        db.update(u)
            .set(u.CHARACTER, into)
            .where(
                u.CHARACTER.eq(from),
                DSL.notExists(
                    DSL.selectOne().from(other).where(other.UNIVERSE.eq(u.UNIVERSE), other.CHARACTER.eq(into))
                ),
            )
            .execute()
        db.deleteFrom(u).where(u.CHARACTER.eq(from)).execute()
    }

    /** The rows of the universe [gone] gone, before it is. */
    fun dropUniverse(gone: Long) {
        val u = NORMALIZED_CHARACTER_UNIVERSE
        db.deleteFrom(u).where(u.UNIVERSE.eq(gone)).execute()
    }

    /**
     * The universes whose characters are read and that have no row: of a database made before the rows were kept, or of
     * a universe of no character.
     */
    fun unmade(): List<Long> {
        val u = NORMALIZED_CHARACTER_UNIVERSE
        return db.select(FANDOM.ID)
            .from(FANDOM)
            .where(FANDOM.CHARACTERS.isTrue, DSL.notExists(DSL.selectOne().from(u).where(u.UNIVERSE.eq(FANDOM.ID))))
            .fetch { it.value1()!! }
    }

    private companion object {
        /** The keys one query asks for at most: the length of its list, not a meaning. */
        const val BATCH = 1000
    }
}
