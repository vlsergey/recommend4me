package io.github.vlsergey.recommend4me.draft

import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.DICTIONARY_CHANGE
import io.github.vlsergey.recommend4me.database.oneOf
import java.time.Instant
import org.jooq.DSLContext

/** What a dictionary the drafts are made by holds: the universes, or the tags. */
enum class DictionaryKind {
    UNIVERSE,
    TAG,
}

/**
 * A change of a dictionary: of a value of the layer ([source] null) — a universe or a tag — or of a site's own value of
 * the [source] bound anew ([key] its key on the site).
 */
data class DictionaryChange(val kind: DictionaryKind, val source: String?, val key: String)

/**
 * THE JOURNAL OF THE CHANGES OF THE DICTIONARIES THE WORKS ARE DRAFTED BY, AS THEY ARE WRITTEN (2026-11-23): every
 * write that changes what a value means to its works names it here, dated — a universe or a tag bound, merged, put
 * under another or taken from under it, its entry's statements or characters read anew; a site's fandom or tag bound
 * anew — and nothing of the works. A change waits till the documents of the index of the list holding it are asked to
 * be written anew, the one waiting longest first, and is dated applied then
 * ([io.github.vlsergey.recommend4me.worklist.ListRelisting]); 7 days after, it goes (owner, 2026-12-15: "a journal of
 * the changes, but do not forget to clean it, say, 7 days"). A change of a dictionary told as every work changed made
 * the index take every item from the first at every merge, and the pass of three hours never ended.
 */
class DictionaryChanges(private val db: DSLContext) {

    /** The [changes] written, dated [at]. */
    fun changed(changes: Collection<DictionaryChange>, at: Instant) {
        if (changes.isEmpty()) return
        val c = DICTIONARY_CHANGE
        db.batch(
                changes.distinct().map { ch ->
                    db.insertInto(c)
                        .set(c.KIND, ch.kind.name)
                        .set(c.SOURCE, ch.source)
                        .set(c.VALUE_KEY, ch.key.take(KEY_WIDTH))
                        .set(c.CHANGED_AT, at)
                }
            )
            .execute()
    }

    /** The values of the layer of the [kind] [keys] changed [at]. */
    fun values(kind: DictionaryKind, keys: Collection<String>, at: Instant) =
        changed(keys.map { DictionaryChange(kind, null, it) }, at)

    /**
     * The next [limit] changes waiting to be applied to the documents of the index of the list, the one waiting longest
     * first, by their numbers: by the index of their waiting.
     */
    fun waiting(limit: Int): Map<Long, DictionaryChange> {
        val c = DICTIONARY_CHANGE
        return db.select(c.ID, c.KIND, c.SOURCE, c.VALUE_KEY)
            .from(c)
            .where(c.APPLYING_WAITS.isNotNull)
            .orderBy(c.APPLYING_WAITS.asc(), c.ID.asc())
            .limit(limit)
            .fetchMap(
                { it.value1()!! },
                { DictionaryChange(DictionaryKind.valueOf(it.value2()!!), it.value3(), it.value4()!!) },
            )
    }

    /** Whether a change waits to be applied. */
    fun anyWaiting(): Boolean = db.fetchExists(DICTIONARY_CHANGE, DICTIONARY_CHANGE.APPLYING_WAITS.isNotNull)

    /** The changes [ids] applied: the documents they reach asked to be written anew [at]. */
    fun applied(ids: Collection<Long>, at: Instant) =
        ids.chunked(BATCH).forEach { chunk ->
            db.update(DICTIONARY_CHANGE)
                .set(DICTIONARY_CHANGE.APPLIED_AT, at)
                .where(DICTIONARY_CHANGE.ID.oneOf(chunk))
                .execute()
        }

    /**
     * The changes applied before [before] gone (owner, 2026-12-15: "a journal of the changes, but do not forget to
     * clean it, say, 7 days"): how many.
     */
    fun cleaned(before: Instant): Int =
        db.deleteFrom(DICTIONARY_CHANGE).where(DICTIONARY_CHANGE.APPLIED_AT.lt(before)).execute()

    private companion object {
        /** The width of the column of a value's key (VARCHAR(500)): a longer one is cut. */
        const val KEY_WIDTH = 500

        /** The changes written by one statement: its length, not a meaning. */
        const val BATCH = 1000
    }
}
