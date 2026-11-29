package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.database.AskedPairs
import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.database.WholeKeys
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.NORMALIZED_TAG_ENTRY
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.TAG_ENTRY
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.TAG_ENTRY_ABOVE
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.TAG_ENTRY_TOO_GENERAL
import java.time.Instant
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * WHAT THE ENTRIES OF THE CATALOGUES OF TAGS ARE A KIND OF, in the user's dictionaries ([db]): the links up from an
 * entry as its catalogue says them, when they were read, and the entries the user said are too general to be a tag
 * above others.
 */
class TagEntryKinds(private val db: DSLContext) {
    /**
     * What the entries [which] asks for are a kind of: the entry to the ones right above it. Of some, by the first
     * columns of the key of the links, the entries joined to them ([AskedPairs]).
     */
    fun aboveLinks(which: Which<TagEntryRef>): Map<TagEntryRef, List<TagEntryRef>> {
        val a = TAG_ENTRY_ABOVE
        val refs = which.keysOr("every link of the entries above")
        if (refs != null && refs.isEmpty()) return emptyMap()
        val from =
            refs
                ?.let { AskedPairs.of(it.map { r -> r.catalogue to r.entry }) }
                ?.let { asked ->
                    asked.table.join(a).on(a.CATALOGUE.eq(asked.first), a.ENTRY.eq(asked.second))
                } ?: a
        return db.select(a.CATALOGUE, a.ENTRY, a.ABOVE)
            .from(from)
            .fetch()
            .groupBy({ TagEntryRef(it.value1()!!, it.value2()!!) }, { TagEntryRef(it.value1()!!, it.value3()!!) })
    }

    /** Of [refs], the entries whose kinds were read, by their keys: the walk up goes on from what is kept of them. */
    fun aboveRead(refs: Collection<TagEntryRef>): Set<TagEntryRef> {
        if (refs.isEmpty()) return emptySet()
        return refs.distinct().chunked(BATCH).flatMapTo(HashSet()) { chunk ->
            db.select(TAG_ENTRY.CATALOGUE, TAG_ENTRY.ENTRY)
                .from(TAG_ENTRY)
                .where(
                    WholeKeys.of(TAG_ENTRY.CATALOGUE, TAG_ENTRY.ENTRY, chunk.groupBy({ it.catalogue }, { it.entry })),
                    TAG_ENTRY.ABOVE_READ_AT.isNotNull,
                )
                .fetch { TagEntryRef(it.value1()!!, it.value2()!!) }
        }
    }

    /**
     * The entries bound to a tag whose kinds were never read: chosen in the database, of the bindings and the entries.
     */
    fun boundNeverAbove(): Set<TagEntryRef> {
        val e = NORMALIZED_TAG_ENTRY
        return db.selectDistinct(e.CATALOGUE, e.ENTRY)
            .from(e)
            .join(TAG_ENTRY)
            .on(TAG_ENTRY.CATALOGUE.eq(e.CATALOGUE), TAG_ENTRY.ENTRY.eq(e.ENTRY))
            .where(TAG_ENTRY.ABOVE_READ_AT.isNull)
            .fetchSet { TagEntryRef(it.value1()!!, it.value2()!!) }
    }

    /** What the kept entry [ref] is a kind of, as its catalogue says now: [above] in place of what was kept. */
    fun keepAbove(ref: TagEntryRef, above: List<String>, now: Instant) = db.transaction { c ->
        val tx = DSL.using(c)
        val a = TAG_ENTRY_ABOVE
        tx.deleteFrom(a).where(a.CATALOGUE.eq(ref.catalogue), a.ENTRY.eq(ref.entry)).execute()
        above.distinct().forEach {
            tx.insertInto(a).set(a.CATALOGUE, ref.catalogue).set(a.ENTRY, ref.entry).set(a.ABOVE, it).execute()
        }
        tx.update(TAG_ENTRY)
            .set(TAG_ENTRY.ABOVE_READ_AT, now)
            .where(TAG_ENTRY.CATALOGUE.eq(ref.catalogue), TAG_ENTRY.ENTRY.eq(ref.entry))
            .execute()
    }

    /** The entries the user said are too general to be a tag above others. */
    fun tooGeneral(): Set<TagEntryRef> {
        val g = TAG_ENTRY_TOO_GENERAL
        return db.select(g.CATALOGUE, g.ENTRY).from(g).fetch { TagEntryRef(it.value1()!!, it.value2()!!) }.toSet()
    }

    /**
     * The user's word that [entry] is too general to be a tag above others — or, [tooGeneral] false, its taking back.
     */
    fun setTooGeneral(entry: TagEntryRef, tooGeneral: Boolean, now: Instant) {
        val g = TAG_ENTRY_TOO_GENERAL
        if (tooGeneral)
            db.insertInto(g)
                .set(g.CATALOGUE, entry.catalogue)
                .set(g.ENTRY, entry.entry)
                .set(g.SAID_AT, now)
                .onDuplicateKeyIgnore()
                .execute()
        else db.deleteFrom(g).where(g.CATALOGUE.eq(entry.catalogue), g.ENTRY.eq(entry.entry)).execute()
    }

    private companion object {
        /** The entries asked for by one query at most: a list of keys in a query, not a meaning. */
        const val BATCH = 500
    }
}
