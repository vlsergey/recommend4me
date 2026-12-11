package io.github.vlsergey.recommend4me.author

import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.NORMALIZED_AUTHOR_ENTRY
import io.github.vlsergey.recommend4me.database.oneOf
import io.github.vlsergey.recommend4me.tag.TagEntryRef
import java.time.Instant
import org.jooq.DSLContext

/** The entries of the catalogues of tags (Wikidata) the normalized authors are bound to, in the dictionaries. */
class AuthorEntryRepository(private val db: DSLContext) {

    /** Every author bound to entries of the catalogues: their id to the entries, the one bound first first. */
    fun all(): Map<Long, List<TagEntryRef>> {
        val e = NORMALIZED_AUTHOR_ENTRY
        return db.select(e.AUTHOR, e.CATALOGUE, e.ENTRY)
            .from(e)
            .orderBy(e.BOUND_AT, e.CATALOGUE, e.ENTRY)
            .fetch()
            .groupBy({ it.value1()!! }, { TagEntryRef(it.value2()!!, it.value3()!!) })
    }

    /**
     * The authors [ids] bound to entries of the catalogues: their id to the entries, the one bound first first —
     * ordered by the query of their chunk, every author's entries all of one chunk.
     */
    fun of(ids: Collection<Long>): Map<Long, List<TagEntryRef>> {
        val e = NORMALIZED_AUTHOR_ENTRY
        return ids.distinct()
            .chunked(BATCH)
            .flatMap { chunk ->
                db.select(e.AUTHOR, e.CATALOGUE, e.ENTRY)
                    .from(e)
                    .where(e.AUTHOR.oneOf(chunk))
                    .orderBy(e.BOUND_AT, e.CATALOGUE, e.ENTRY)
                    .fetch()
            }
            .groupBy({ it.value1()!! }, { TagEntryRef(it.value2()!!, it.value3()!!) })
    }

    /** The authors bound to each of the entries [refs]: the entries found of a catalogue, say. */
    fun boundTo(refs: Collection<TagEntryRef>): Map<TagEntryRef, List<Long>> {
        val e = NORMALIZED_AUTHOR_ENTRY
        return refs
            .distinct()
            .flatMap { ref ->
                db.select(e.AUTHOR).from(e).where(e.CATALOGUE.eq(ref.catalogue), e.ENTRY.eq(ref.entry)).fetch {
                    ref to it.value1()!!
                }
            }
            .groupBy({ it.first }, { it.second })
    }

    /** The author [id] bound to the entry [ref] besides the ones they are — or, [bound] false, no more to it. */
    fun bind(id: Long, ref: TagEntryRef, bound: Boolean, now: Instant) {
        val e = NORMALIZED_AUTHOR_ENTRY
        if (bound)
            db.insertInto(e)
                .set(e.AUTHOR, id)
                .set(e.CATALOGUE, ref.catalogue)
                .set(e.ENTRY, ref.entry)
                .set(e.BOUND_AT, now)
                .onDuplicateKeyIgnore()
                .execute()
        else db.deleteFrom(e).where(e.AUTHOR.eq(id), e.CATALOGUE.eq(ref.catalogue), e.ENTRY.eq(ref.entry)).execute()
    }

    private companion object {
        /** The authors read by one query at most: a list of keys in a query, not a meaning. */
        const val BATCH = 1000
    }
}
