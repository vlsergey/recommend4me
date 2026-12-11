package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.database.AskedPairs
import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.database.WholeKeys
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.NORMALIZED_TAG_ENTRY
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.TAG_ENTRY
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.TAG_ENTRY_TEXT
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.TAG_VECTOR
import io.github.vlsergey.recommend4me.database.oneOf
import java.time.Instant
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.impl.DSL

/** An entry of a catalogue a tag is bound to: "wikidata", "Q305561". */
data class TagEntryRef(val catalogue: String, val entry: String)

/**
 * THE ENTRIES OF THE CATALOGUES THE TAGS ARE BOUND TO, in the user's dictionaries ([db]): every binding of a tag to an
 * entry, the entries as their catalogues gave them, what each is a kind of, and the entries the user said are too
 * general to be a tag above others.
 */
class TagEntryRepository(private val db: DSLContext) {

    /** What the entries are a kind of, as their catalogues say: read up from them and kept. */
    val kinds = TagEntryKinds(db)

    /**
     * The tags [which] asks for bound to entries of the catalogues: tag id to its entries, the one bound first first.
     */
    fun entriesOfTags(which: Which<Long>): Map<Long, List<TagEntryRef>> {
        val e = NORMALIZED_TAG_ENTRY
        val chunks = which.keysOr("every tag's entries")?.distinct()?.chunked(BATCH) ?: listOf(null)
        // Ordered in the database: every tag's entries are of one chunk, each in its order
        return chunks
            .flatMap { chunk ->
                db.select(e.TAG, e.CATALOGUE, e.ENTRY)
                    .from(e)
                    .where(chunk?.let { e.TAG.oneOf(it) } ?: DSL.noCondition())
                    .orderBy(e.BOUND_AT, e.CATALOGUE, e.ENTRY)
                    .fetch()
            }
            .groupBy({ it.value1()!! }, { TagEntryRef(it.value2()!!, it.value3()!!) })
    }

    /** The tags bound to the entry [ref], by the index of the entries. */
    fun tagsOfEntry(ref: TagEntryRef): List<Long> {
        val e = NORMALIZED_TAG_ENTRY
        return db.select(e.TAG)
            .from(e)
            .where(e.CATALOGUE.eq(ref.catalogue), e.ENTRY.eq(ref.entry))
            .orderBy(e.BOUND_AT)
            .fetch { it.value1()!! }
    }

    /** The tag [id] bound to the entry [ref] besides the ones it is — or, [bound] false, no more to it. */
    fun bindEntry(id: Long, ref: TagEntryRef, bound: Boolean, now: Instant) {
        val e = NORMALIZED_TAG_ENTRY
        // The entry's names are the tag's, or no more
        TagVectorRepository(db).forgetVectors(listOf(id))
        if (bound) {
            db.insertInto(e)
                .set(e.TAG, id)
                .set(e.CATALOGUE, ref.catalogue)
                .set(e.ENTRY, ref.entry)
                .set(e.BOUND_AT, now)
                .onDuplicateKeyIgnore()
                .execute()
        } else {
            db.deleteFrom(e).where(e.TAG.eq(id), e.CATALOGUE.eq(ref.catalogue), e.ENTRY.eq(ref.entry)).execute()
        }
    }

    /** The entry of [catalogue] as the catalogue gave it now: its texts in place of those kept. */
    fun keepEntry(catalogue: String, entry: TagEntry, now: Instant) = db.transaction { c ->
        val tx = DSL.using(c)
        tx.insertInto(TAG_ENTRY)
            .set(TAG_ENTRY.CATALOGUE, catalogue)
            .set(TAG_ENTRY.ENTRY, entry.id)
            .set(TAG_ENTRY.URL, entry.url.take(URL_WIDTH))
            .set(TAG_ENTRY.FETCHED_AT, now)
            .onDuplicateKeyUpdate()
            .set(TAG_ENTRY.URL, entry.url.take(URL_WIDTH))
            .set(TAG_ENTRY.FETCHED_AT, now)
            .execute()
        val t = TAG_ENTRY_TEXT
        tx.deleteFrom(t).where(t.CATALOGUE.eq(catalogue), t.ENTRY.eq(entry.id)).execute()
        fun put(language: String, kind: String, texts: List<String>) = texts.forEachIndexed { i, text ->
            tx.insertInto(t)
                .set(t.CATALOGUE, catalogue)
                .set(t.ENTRY, entry.id)
                .set(t.LANGUAGE, language)
                .set(t.KIND, kind)
                .set(t.POSITION, i)
                .set(t.TEXT, text.take(TEXT_WIDTH))
                .execute()
        }
        entry.labels.forEach { (language, text) -> put(language, LABEL, listOf(text)) }
        entry.aliases.forEach { (language, texts) -> put(language, ALIAS, texts) }
        entry.descriptions.forEach { (language, text) -> put(language, DESCRIPTION, listOf(text)) }
        // The names of the tags bound to it may be others now
        val e = NORMALIZED_TAG_ENTRY
        tx.deleteFrom(TAG_VECTOR)
            .where(
                TAG_VECTOR.TAG.`in`(DSL.select(e.TAG).from(e).where(e.CATALOGUE.eq(catalogue), e.ENTRY.eq(entry.id)))
            )
            .execute()
    }

    /**
     * The entries of the catalogues the tags [which] names are bound to, kept, by the tag's id — every tag only with
     * what the queue gave: the bindings and the entries read at once.
     */
    fun boundOfTags(which: Which<Long>): Map<Long, List<BoundEntry>> {
        val refs = entriesOfTags(which)
        val kept = keptEntries(Which.of(refs.values.flatten().toSet()))
        return refs.mapValues { (_, list) ->
            list.mapNotNull { ref -> kept[ref]?.let { BoundEntry(ref.catalogue, it) } }
        }
    }

    /** The entries kept — those [which] asks for — with their texts: by reference. */
    fun keptEntries(which: Which<TagEntryRef>): Map<TagEntryRef, TagEntry> {
        val refs = which.keysOr("every entry kept")
        if (refs != null && refs.isEmpty()) return emptyMap()
        // Of the [refs] alone by their keys, a [BATCH] of them a query; of every entry when none given
        val chunks = refs?.distinct()?.chunked(BATCH) ?: listOf(null)
        // The entries by their keys asked whole: H2 walks the whole table for a chain of "or" of pairs, and every entry
        // of a catalogue for a list of its entries
        fun refsOf(catalogue: Field<String?>, entry: Field<String?>, chunk: List<TagEntryRef>?): Condition =
            chunk?.let { WholeKeys.of(catalogue, entry, it.groupBy({ r -> r.catalogue }, { r -> r.entry })) }
                ?: DSL.noCondition()
        val urls =
            chunks
                .flatMap { chunk ->
                    db.select(TAG_ENTRY.CATALOGUE, TAG_ENTRY.ENTRY, TAG_ENTRY.URL)
                        .from(TAG_ENTRY)
                        .where(refsOf(TAG_ENTRY.CATALOGUE, TAG_ENTRY.ENTRY, chunk))
                        .fetch { TagEntryRef(it.value1()!!, it.value2()!!) to it.value3()!! }
                }
                .toMap()
        val t = TAG_ENTRY_TEXT
        val texts =
            chunks
                .flatMap { chunk ->
                    // The texts by the first two columns of their key, the entries joined to them ([AskedPairs])
                    val from =
                        chunk
                            ?.let { AskedPairs.of(it.map { r -> r.catalogue to r.entry }) }
                            ?.let { asked ->
                                asked.table.join(t).on(t.CATALOGUE.eq(asked.first), t.ENTRY.eq(asked.second))
                            } ?: t
                    db.select(t.CATALOGUE, t.ENTRY, t.LANGUAGE, t.KIND, t.TEXT, t.POSITION).from(from).fetch()
                }
                .sortedBy { it.value6() }
                .groupBy { TagEntryRef(it.value1()!!, it.value2()!!) }
        return urls.mapValues { (ref, url) ->
            val own = texts[ref].orEmpty()
            fun of(kind: String) = own.filter { it.value4() == kind }.groupBy({ it.value3()!! }, { it.value5()!! })
            TagEntry(
                ref.entry,
                of(LABEL).mapValues { it.value.first() },
                of(ALIAS),
                of(DESCRIPTION).mapValues { it.value.first() },
                url,
            )
        }
    }

    private companion object {
        /** The widest address of an entry's page kept: the width of its column. */
        const val URL_WIDTH = 1000

        /** The widest text of an entry kept — a label, an alias, a description: the width of its column. */
        const val TEXT_WIDTH = 2000

        const val LABEL = "L"
        const val ALIAS = "A"
        const val DESCRIPTION = "D"

        /** The tags or entries asked for by one query at most: a list of keys in a query, not a meaning. */
        const val BATCH = 500
    }
}
