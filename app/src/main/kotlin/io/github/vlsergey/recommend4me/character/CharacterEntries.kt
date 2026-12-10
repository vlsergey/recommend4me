package io.github.vlsergey.recommend4me.character

import io.github.vlsergey.recommend4me.database.WholeKeys
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.CHARACTER_ENTRY
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.NORMALIZED_CHARACTER
import java.time.Instant
import org.jooq.DSLContext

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

    /**
     * The character [from] merged into [into]: its entries are [into]'s, the name the user gave it too when [into] has
     * none; it is no more.
     */
    fun merge(from: Long, into: Long) {
        if (from == into) return
        val n = NORMALIZED_CHARACTER
        val e = CHARACTER_ENTRY
        db.update(e).set(e.NORMALIZED, into).where(e.NORMALIZED.eq(from)).execute()
        db.select(n.NAME, n.NAMED_AT).from(n).where(n.ID.eq(from)).fetchOne()?.let { (name, at) ->
            if (name != null)
                db.update(n).set(n.NAME, name).set(n.NAMED_AT, at).where(n.ID.eq(into), n.NAME.isNull).execute()
        }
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
        val bound = of(source, entries)
        if (bound.isEmpty()) return emptySet()
        val e = CHARACTER_ENTRY
        bound.keys.chunked(BATCH).forEach { chunk ->
            db.deleteFrom(e).where(WholeKeys.of(e.SOURCE, e.ENTRY, source, chunk)).execute()
        }
        val ids = bound.values.toSet()
        val left =
            ids.chunked(BATCH).flatMapTo(HashSet()) { chunk ->
                db.selectDistinct(e.NORMALIZED).from(e).where(e.NORMALIZED.`in`(chunk)).fetch { it.value1()!! }
            }
        val gone = ids - left
        gone.chunked(BATCH).forEach { chunk ->
            db.deleteFrom(NORMALIZED_CHARACTER).where(NORMALIZED_CHARACTER.ID.`in`(chunk)).execute()
        }
        return gone
    }

    /** The names the user gave the characters [ids] over the catalogues', by their numbers: those named alone. */
    fun localNames(ids: Collection<Long>): Map<Long, String> {
        val n = NORMALIZED_CHARACTER
        return ids.distinct()
            .chunked(BATCH)
            .flatMap { chunk ->
                db.select(n.ID, n.NAME).from(n).where(n.ID.`in`(chunk), n.NAME.isNotNull).fetch {
                    it.value1()!! to it.value2()!!
                }
            }
            .toMap()
    }

    /** The name the user gives the character [id] over the catalogues'; null or blank takes it back. */
    fun setLocalName(id: Long, name: String?, now: Instant) {
        val n = NORMALIZED_CHARACTER
        val given = name?.trim()?.takeIf { it.isNotEmpty() }?.take(NAME_WIDTH)
        db.update(n).set(n.NAME, given).set(n.NAMED_AT, given?.let { now }).where(n.ID.eq(id)).execute()
    }

    /** A new character, of no entry yet: its number. */
    private fun made(): Long =
        db.insertInto(NORMALIZED_CHARACTER)
            .defaultValues()
            .returningResult(NORMALIZED_CHARACTER.ID)
            .fetchOne()!!
            .value1()!!

    private companion object {
        /** The keys one query asks for at most: the length of its list, not a meaning. */
        const val BATCH = 1000

        /** The width of the column of the name the user gives a character (VARCHAR(1000)): a longer one is cut. */
        const val NAME_WIDTH = 1000
    }
}
