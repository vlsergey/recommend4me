package io.github.vlsergey.recommend4me.agent

import io.github.vlsergey.recommend4me.database.agents.tables.references.UNIVERSE_FACT
import io.github.vlsergey.recommend4me.database.oneOf
import java.time.Instant
import org.jooq.DSLContext

/** What is known of a universe's canon, as kept: the universe and the tag made of it by their numbers. */
class FactRow(
    val id: Long,
    val universe: Long,
    val group: String,
    val name: String,
    val text: String?,
    val ordinal: Int?,
    val whenSaid: String?,
    val source: String?,
    val quote: String?,
    val tag: Long?,
    val reader: String,
    val saidAt: Instant,
)

/** A fact to write of a universe. */
class NewFact(
    val group: String,
    val name: String,
    val text: String?,
    val ordinal: Int?,
    val whenSaid: String?,
    val source: String?,
    val quote: String?,
    val reader: String,
)

/**
 * WHAT THE AI AGENTS KNOW OF THE UNIVERSES' CANONS, in the agents' database ([db]) (docs/tagging.md, section 2): of a
 * universe by its number in the dictionaries, the tag made of it by its.
 */
class UniverseFactRepository(private val db: DSLContext) {

    /** The facts of the universe [universe], in the canon's time line, those of none after. */
    fun ofUniverse(universe: Long): List<FactRow> {
        val f = UNIVERSE_FACT
        return db.selectFrom(f).where(f.FANDOM.eq(universe)).orderBy(f.ORDINAL.asc().nullsLast(), f.ID).fetch { r ->
            FactRow(
                r.id!!,
                r.fandom!!,
                r.tagGroup!!,
                r.name!!,
                r.text,
                r.ordinal,
                r.whenSaid,
                r.source,
                r.quote,
                r.tag,
                r.reader!!,
                r.saidAt!!,
            )
        }
    }

    /** The universe of the fact [id]; none of a fact that is not. */
    fun universeOf(id: Long): Long? =
        db.select(UNIVERSE_FACT.FANDOM).from(UNIVERSE_FACT).where(UNIVERSE_FACT.ID.eq(id)).fetchOne()?.value1()

    /** The [facts] of the universe [universe] written; their ids, in their order. */
    fun add(universe: Long, facts: List<NewFact>, now: Instant): List<Long> {
        val f = UNIVERSE_FACT
        return facts.map { n ->
            db.insertInto(f)
                .set(f.FANDOM, universe)
                .set(f.TAG_GROUP, n.group)
                .set(f.NAME, n.name)
                .set(f.TEXT, n.text)
                .set(f.ORDINAL, n.ordinal)
                .set(f.WHEN_SAID, n.whenSaid)
                .set(f.SOURCE, n.source)
                .set(f.QUOTE, n.quote)
                .set(f.READER, n.reader)
                .set(f.SAID_AT, now)
                .returningResult(f.ID)
                .fetchOne()!!
                .value1()!!
        }
    }

    /** The fact [id] bound to the tag [tag] made of it; to none, of null. */
    fun bind(id: Long, tag: Long?) {
        db.update(UNIVERSE_FACT).set(UNIVERSE_FACT.TAG, tag).where(UNIVERSE_FACT.ID.eq(id)).execute()
    }

    /** The fact [id] gone. */
    fun delete(id: Long) {
        db.deleteFrom(UNIVERSE_FACT).where(UNIVERSE_FACT.ID.eq(id)).execute()
    }

    /** Of the universes [ids], those some fact is of: by the index of the facts' universes. */
    fun known(ids: Collection<Long>): Set<Long> =
        ids.distinct().chunked(BATCH).flatMapTo(HashSet()) { chunk ->
            db.selectDistinct(UNIVERSE_FACT.FANDOM).from(UNIVERSE_FACT).where(UNIVERSE_FACT.FANDOM.oneOf(chunk)).fetch {
                it.value1()!!
            }
        }

    // --- What a foreign key would do: the universes and the tags of the dictionaries changed ---

    /** The facts of the universe [from], merged into [into], made of it. */
    fun universeMerged(from: Long, into: Long) {
        db.update(UNIVERSE_FACT).set(UNIVERSE_FACT.FANDOM, into).where(UNIVERSE_FACT.FANDOM.eq(from)).execute()
    }

    /** The facts the tag [from] was made of, merged into [into], made into [into]. */
    fun tagMerged(from: Long, into: Long) {
        db.update(UNIVERSE_FACT).set(UNIVERSE_FACT.TAG, into).where(UNIVERSE_FACT.TAG.eq(from)).execute()
    }

    private companion object {
        /** The universes asked by one statement at most: a list of keys in a query, not a meaning. */
        const val BATCH = 1000
    }
}
