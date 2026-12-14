package io.github.vlsergey.recommend4me.character

import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.database.WholeKeys
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.CHARACTER_ENTRY
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.NORMALIZED_CHARACTER
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE_CHARACTER
import io.github.vlsergey.recommend4me.database.oneOf
import io.github.vlsergey.recommend4me.universe.UniverseKey
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * THE NORMALIZED CHARACTERS AND THE ENTRIES THEY ARE OF (owner, 2026-12-10): a character is the application's own, by
 * its number, whichever catalogue or site named it — an entry of a catalogue ("wikidata", "Q174009") or of a site (its
 * own key of the character), each one character's, two entries of one character two rows of one number. Read by the
 * keys asked alone; written within the transaction [db] is of, when it is one.
 */
class CharacterEntries(private val db: DSLContext) {

    /**
     * Every one of the [entries] of the [source] bound to a character — one bound to none given one of its own: entry
     * to its character's number.
     */
    fun bind(source: String, entries: Collection<String>): Map<String, Long> {
        val bound = of(source, entries).toMutableMap()
        val e = CHARACTER_ENTRY
        entries
            .filter { it !in bound }
            .distinct()
            .forEach { entry ->
                val id = made()
                db.insertInto(e).set(e.SOURCE, source).set(e.ENTRY, entry).set(e.NORMALIZED, id).execute()
                bound[entry] = id
            }
        return bound
    }

    /** The characters of the [entries] of the [source] bound to one: entry to its character's number. */
    fun of(source: String, entries: Collection<String>): Map<String, Long> {
        val e = CHARACTER_ENTRY
        return entries
            .distinct()
            .chunked(BATCH)
            .flatMap { chunk ->
                db.select(e.ENTRY, e.NORMALIZED).from(e).where(WholeKeys.of(e.SOURCE, e.ENTRY, source, chunk)).fetch {
                    it.value1()!! to it.value2()!!
                }
            }
            .toMap()
    }

    /** Every entry of a catalogue or a site bound to a character, with the number of its character. */
    fun every(which: Which.Every): Map<UniverseKey, Long> =
        which.reads.reading("every entry of the characters") {
            val e = CHARACTER_ENTRY
            db.select(e.SOURCE, e.ENTRY, e.NORMALIZED).from(e).fetch().associate {
                UniverseKey(it.value1()!!, it.value2()!!) to it.value3()!!
            }
        }

    /**
     * The entries of the characters [ids], by their numbers: of each its entries ("<catalogue>:<id>"), one merged into
     * no other entry of a universe first — the one the character goes by.
     */
    fun entriesOf(ids: Collection<Long>): Map<Long, List<UniverseKey>> {
        val e = CHARACTER_ENTRY
        val c = UNIVERSE_CHARACTER
        val merged =
            DSL.field(
                DSL.exists(
                    DSL.selectOne()
                        .from(c)
                        .where(c.CATALOGUE.eq(e.SOURCE), c.CHARACTER_ID.eq(e.ENTRY), c.MAIN_ID.isNotNull)
                )
            )
        return ids.distinct()
            .chunked(BATCH)
            .flatMap { chunk ->
                db.select(e.NORMALIZED, e.SOURCE, e.ENTRY, merged).from(e).where(e.NORMALIZED.oneOf(chunk)).fetch {
                    Triple(it.value1()!!, UniverseKey(it.value2()!!, it.value3()!!), it.value4() == true)
                }
            }
            .sortedWith(compareBy({ it.third }, { it.second.catalogue }, { it.second.id }))
            .groupBy({ it.first }, { it.second })
    }

    /**
     * The character [from] merged into [into]: its entries are [into]'s, the name the user gave it too when [into] has
     * none; it is no more. The characters merged into it ([CharacterMerging]) are merged into [into]'s main one — no
     * chain —, [into] itself a character of its own again when it was merged into [from].
     */
    fun merge(from: Long, into: Long) {
        if (from == into) return
        val n = NORMALIZED_CHARACTER
        val e = CHARACTER_ENTRY
        val merging = CharacterMerging(db)
        if (merging.mainsOf(listOf(into))[into] == from) merging.split(into)
        val main = merging.mainsOf(listOf(into))[into] ?: into
        db.update(n).set(n.MERGED_INTO, main).where(n.MERGED_INTO.eq(from)).execute()
        db.update(e).set(e.NORMALIZED, into).where(e.NORMALIZED.eq(from)).execute()
        db.select(n.NAME, n.NAMED_AT).from(n).where(n.ID.eq(from)).fetchOne()?.let { (name, at) ->
            if (name != null)
                db.update(n).set(n.NAME, name).set(n.NAMED_AT, at).where(n.ID.eq(into), n.NAME.isNull).execute()
        }
        CharacterUniverses(db).moveCharacter(from, into)
        db.deleteFrom(n).where(n.ID.eq(from)).execute()
    }

    /**
     * The [entry] of the [source] parted from the character it is of with other entries, given one of its own: the
     * character it was of keeps what was said of it. Its number; that of its character when it is the only entry of it,
     * or of none.
     */
    fun part(source: String, entry: String): Long {
        val e = CHARACTER_ENTRY
        val was = bind(source, listOf(entry)).getValue(entry)
        val others = db.fetchCount(e, e.NORMALIZED.eq(was), e.SOURCE.ne(source).or(e.ENTRY.ne(entry)))
        if (others == 0) return was
        val id = made()
        db.update(e).set(e.NORMALIZED, id).where(e.SOURCE.eq(source), e.ENTRY.eq(entry)).execute()
        return id
    }

    /**
     * The [entries] of the [source] gone, and the characters of no entry left with them: what was said of those is gone
     * first, by its keys. The numbers of the characters gone.
     */
    fun drop(source: String, entries: Collection<String>): Set<Long> {
        val gone = orphanedBy(source, entries)
        val e = CHARACTER_ENTRY
        entries.distinct().chunked(BATCH).forEach { chunk ->
            db.deleteFrom(e).where(WholeKeys.of(e.SOURCE, e.ENTRY, source, chunk)).execute()
        }
        CharacterMerging(db).released(gone)
        CharacterUniverses(db).dropCharacters(gone)
        gone.chunked(BATCH).forEach { chunk ->
            db.deleteFrom(NORMALIZED_CHARACTER).where(NORMALIZED_CHARACTER.ID.oneOf(chunk)).execute()
        }
        return gone
    }

    /** The characters the [entries] of the [source] are of that have no entry beside them: what goes with them. */
    fun orphanedBy(source: String, entries: Collection<String>): Set<Long> {
        val bound = of(source, entries)
        val going = bound.keys
        val e = CHARACTER_ENTRY
        val ids = bound.values.toSet()
        val kept =
            ids.chunked(BATCH).flatMapTo(HashSet()) { chunk ->
                db.select(e.NORMALIZED, e.SOURCE, e.ENTRY).from(e).where(e.NORMALIZED.oneOf(chunk)).fetch().mapNotNull {
                    it.value1()!!.takeUnless { _ -> it.value2() == source && it.value3() in going }
                }
            }
        return ids - kept
    }

    /** Of the characters [ids], by their numbers, those there are. */
    fun existing(ids: Collection<Long>): Set<Long> {
        val n = NORMALIZED_CHARACTER
        return ids.distinct().chunked(BATCH).flatMapTo(HashSet()) { chunk ->
            db.select(n.ID).from(n).where(n.ID.oneOf(chunk)).fetch { it.value1()!! }
        }
    }

    /** A new character, of no entry yet: its number. */
    fun made(): Long =
        db.insertInto(NORMALIZED_CHARACTER)
            .defaultValues()
            .returningResult(NORMALIZED_CHARACTER.ID)
            .fetchOne()!!
            .value1()!!

    private companion object {
        /** The keys one query asks for at most: the length of its list, not a meaning. */
        const val BATCH = 1000
    }
}
