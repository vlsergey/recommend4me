package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.database.AskedKeys
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.NORMALIZED_TAG_UNIVERSE
import io.github.vlsergey.recommend4me.database.oneOf
import java.time.Instant
import org.jooq.DSLContext
import org.jooq.impl.DSL

/** A universe a tag is bound to by hand, by the owner or by the AI [agent]. */
class HandLink(val tag: Long, val universe: Long, val agent: String?)

/**
 * THE UNIVERSES THE TAGS ARE BOUND TO BY HAND, in the user's dictionaries ([db]) (docs/tagging.md, section 3): the
 * owner's word, or an AI agent's, kept with who said it — none of the owner's, else the agent's name. An agent changes
 * only the links of agents; the owner's word on a link makes it the owner's. Tags merged and universes merged take
 * their links with them. What the sites say is read beside them ([TagSorts]), never kept here.
 */
class TagHandUniverses(private val db: DSLContext) {

    /**
     * The universes the tags [keys] — every one, null, read whole by the caller's leave ([TagSorts.of]) — are bound to
     * by hand, and who bound them.
     */
    fun of(keys: Collection<Long>?): List<HandLink> {
        val u = NORMALIZED_TAG_UNIVERSE
        val query =
            if (keys == null) db.select(u.TAG, u.UNIVERSE, u.SAID_BY).from(u)
            else {
                val asked = AskedKeys.numbers(keys)
                db.select(u.TAG, u.UNIVERSE, u.SAID_BY).from(asked.table).join(u).on(u.TAG.eq(asked.key))
            }
        return query.fetch { HandLink(it.value1()!!, it.value2()!!, it.value3()) }
    }

    /**
     * The tags [ids] bound to the [universe] by hand, said by the AI agent [agent] — none: by the owner. The owner's
     * word makes a link bound before the owner's; an agent's leaves one bound before as it was.
     */
    fun bind(ids: Collection<Long>, universe: Long, agent: String?, now: Instant) {
        val u = NORMALIZED_TAG_UNIVERSE
        ids.distinct().forEach { id ->
            val insert =
                db.insertInto(u).set(u.TAG, id).set(u.UNIVERSE, universe).set(u.SAID_BY, agent).set(u.SAID_AT, now)
            if (agent == null)
                insert.onDuplicateKeyUpdate().set(u.SAID_BY, null as String?).set(u.SAID_AT, now).execute()
            else insert.onDuplicateKeyIgnore().execute()
        }
    }

    /**
     * The tags [ids] bound to the [universe] by hand no more — to every universe, of none —, said by the AI agent
     * [agent]: the links of agents alone; none — the owner —, every one. The sites' word stays.
     */
    fun unbind(ids: Collection<Long>, universe: Long?, agent: String?) {
        val u = NORMALIZED_TAG_UNIVERSE
        ids.distinct().chunked(BATCH).forEach { chunk ->
            db.deleteFrom(u)
                .where(
                    u.TAG.oneOf(chunk),
                    universe?.let { u.UNIVERSE.eq(it) } ?: DSL.noCondition(),
                    if (agent == null) DSL.noCondition() else u.SAID_BY.isNotNull,
                )
                .execute()
        }
    }

    /**
     * Of the universes [ids], those some tag is bound to by hand: by the index of the tags' universes. One a site's tag
     * is of by its fandom has that fandom bound to it.
     */
    fun tagged(ids: Collection<Long>): Set<Long> =
        ids.distinct().chunked(BATCH).flatMapTo(HashSet()) { chunk ->
            db.selectDistinct(NORMALIZED_TAG_UNIVERSE.UNIVERSE)
                .from(NORMALIZED_TAG_UNIVERSE)
                .where(NORMALIZED_TAG_UNIVERSE.UNIVERSE.oneOf(chunk))
                .fetch { it.value1()!! }
        }

    /** The tags bound by hand to the universe [from], merged into [into], bound to it: once, if bound to both. */
    fun universeMerged(from: Long, into: Long) {
        val u = NORMALIZED_TAG_UNIVERSE
        val both = db.select(u.TAG).from(u).where(u.UNIVERSE.eq(into))
        db.deleteFrom(u).where(u.UNIVERSE.eq(from), u.TAG.`in`(both)).execute()
        db.update(u).set(u.UNIVERSE, into).where(u.UNIVERSE.eq(from)).execute()
    }

    /** The universes the tag [from], merged into [into], was bound to by hand, bound [into]: once, if bound to both. */
    fun tagMerged(from: Long, into: Long) {
        val u = NORMALIZED_TAG_UNIVERSE
        val both = db.select(u.UNIVERSE).from(u).where(u.TAG.eq(into))
        db.deleteFrom(u).where(u.TAG.eq(from), u.UNIVERSE.`in`(both)).execute()
        db.update(u).set(u.TAG, into).where(u.TAG.eq(from)).execute()
    }

    private companion object {
        /** The tags written by one statement at most: a list of keys in a query, not a meaning. */
        const val BATCH = 1000
    }
}
