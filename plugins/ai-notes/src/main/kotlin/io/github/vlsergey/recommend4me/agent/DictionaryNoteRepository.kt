package io.github.vlsergey.recommend4me.agent

import io.github.vlsergey.recommend4me.database.agents.tables.references.DICTIONARY_NOTE
import io.github.vlsergey.recommend4me.database.oneOf
import java.time.Instant
import org.jooq.DSLContext
import org.jooq.impl.DSL

/** A note of a tag or of a universe, as kept: the one it is of by its number in the dictionaries, the other none. */
class NoteRow(
    val id: Long,
    val tag: Long?,
    val universe: Long?,
    val text: String,
    val source: String?,
    val agent: String,
    val saidAt: Instant,
)

/** A note to write: of the tag [tag] or of the universe [universe], by their numbers. */
class NewNote(val tag: Long?, val universe: Long?, val text: String, val source: String?, val agent: String)

/**
 * WHAT THE AI AGENTS KEEP IN MIND OF THE TAGS AND THE UNIVERSES, in the agents' database ([db]) (owner, 2026-12-16: "a
 * table of notes on the tags, to look into when you do not know what a tag is about"; "of the universes too, used as a
 * memory"): of a tag or a universe by its number in the dictionaries.
 */
class DictionaryNoteRepository(private val db: DSLContext) {

    /** The notes of the tags [tags], then of the universes [universes], each in the order written. */
    fun of(tags: Collection<Long>, universes: Collection<Long>): List<NoteRow> {
        val n = DICTIONARY_NOTE
        val ofTags = if (tags.isEmpty()) DSL.falseCondition() else n.TAG.oneOf(tags.distinct())
        val ofUniverses = if (universes.isEmpty()) DSL.falseCondition() else n.UNIVERSE.oneOf(universes.distinct())
        return db.selectFrom(n).where(ofTags.or(ofUniverses)).orderBy(n.TAG.asc().nullsLast(), n.UNIVERSE, n.ID).fetch {
            NoteRow(it.id!!, it.tag, it.universe, it.text!!, it.source, it.agent!!, it.saidAt!!)
        }
    }

    /** The note [id]; none of a note that is not. */
    fun find(id: Long): NoteRow? =
        db.selectFrom(DICTIONARY_NOTE).where(DICTIONARY_NOTE.ID.eq(id)).fetchOne {
            NoteRow(it.id!!, it.tag, it.universe, it.text!!, it.source, it.agent!!, it.saidAt!!)
        }

    /** The [notes] written; their ids, in their order. */
    fun add(notes: List<NewNote>, now: Instant): List<Long> {
        val n = DICTIONARY_NOTE
        return notes.map { note ->
            db.insertInto(n)
                .set(n.TAG, note.tag)
                .set(n.UNIVERSE, note.universe)
                .set(n.TEXT, note.text)
                .set(n.SOURCE, note.source)
                .set(n.AGENT, note.agent)
                .set(n.SAID_AT, now)
                .returningResult(n.ID)
                .fetchOne()!!
                .value1()!!
        }
    }

    /** The note [id] gone. */
    fun delete(id: Long) {
        db.deleteFrom(DICTIONARY_NOTE).where(DICTIONARY_NOTE.ID.eq(id)).execute()
    }

    /** Of the universes [ids], those some note is of: by the index of the notes' universes. */
    fun noted(ids: Collection<Long>): Set<Long> =
        ids.distinct().chunked(BATCH).flatMapTo(HashSet()) { chunk ->
            db.selectDistinct(DICTIONARY_NOTE.UNIVERSE)
                .from(DICTIONARY_NOTE)
                .where(DICTIONARY_NOTE.UNIVERSE.oneOf(chunk))
                .fetch { it.value1()!! }
        }

    // --- What a foreign key would do: the tags and the universes of the dictionaries merged ---

    /** The notes of the tag [from], merged into [into], of it. */
    fun tagMerged(from: Long, into: Long) {
        db.update(DICTIONARY_NOTE).set(DICTIONARY_NOTE.TAG, into).where(DICTIONARY_NOTE.TAG.eq(from)).execute()
    }

    /** The notes of the universe [from], merged into [into], of it. */
    fun universeMerged(from: Long, into: Long) {
        db.update(DICTIONARY_NOTE)
            .set(DICTIONARY_NOTE.UNIVERSE, into)
            .where(DICTIONARY_NOTE.UNIVERSE.eq(from))
            .execute()
    }

    private companion object {
        /** The universes asked by one statement at most: a list of keys in a query, not a meaning. */
        const val BATCH = 1000
    }
}
