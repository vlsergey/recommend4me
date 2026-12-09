package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.database.AskedKeys
import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.FANDOM
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.NORMALIZED_TAG
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.TAG_GROUP
import org.jooq.DSLContext

/** A group of the tags: its key, its place in the order shown, whether a work not graded hides its tags. */
class TagGroupRow(val key: String, val position: Int, val spoiler: Boolean)

/** What sort a tag is: its group, and the universe it is of — none of a general tag. */
class TagSort(val group: String, val universe: Long?)

/**
 * THE GROUP AND THE UNIVERSE OF EVERY TAG, in the user's dictionaries ([db]) (docs/tagging.md, section 2): the groups
 * one list for the whole application, a tag in "misc" till it is sorted; a tag of a universe offered to the works of
 * that universe alone.
 */
class TagSorts(private val db: DSLContext) {

    /** The groups in their order: a page of the few there are, chosen in the database. */
    fun groups(): List<TagGroupRow> =
        db.select(TAG_GROUP.KEY, TAG_GROUP.POSITION, TAG_GROUP.SPOILER)
            .from(TAG_GROUP)
            .orderBy(TAG_GROUP.POSITION)
            .limit(GROUPS_AT_MOST)
            .fetch { TagGroupRow(it.value1()!!, it.value2()!!, it.value3()!!) }

    /**
     * The group and the universe of the tags [which] asks for: of some by their keys, joined to them by the index; of
     * every one, read whole.
     */
    fun of(which: Which<Long>): Map<Long, TagSort> {
        val t = NORMALIZED_TAG
        val keys = which.keysOr("the group and the universe of every tag")
        val query =
            if (keys == null) db.select(t.ID, t.TAG_GROUP, t.FANDOM).from(t)
            else {
                if (keys.isEmpty()) return emptyMap()
                val asked = AskedKeys.numbers(keys)
                db.select(t.ID, t.TAG_GROUP, t.FANDOM).from(asked.table).join(t).on(t.ID.eq(asked.key))
            }
        return query.fetch().associate { it.value1()!! to TagSort(it.value2()!!, it.value3()) }
    }

    /**
     * Of the tags [which] asks for, the universe of each that is of one — by their keys, or every tag of a universe by
     * the index of the tags' universes: tag to its universe.
     */
    fun universesOf(which: Which<Long>): Map<Long, Long> {
        val t = NORMALIZED_TAG
        val keys = which.keysOr("the universe of every tag of one")
        val query =
            if (keys == null) db.select(t.ID, t.FANDOM).from(t).where(t.FANDOM.isNotNull)
            else {
                if (keys.isEmpty()) return emptyMap()
                val asked = AskedKeys.numbers(keys)
                db.select(t.ID, t.FANDOM).from(asked.table).join(t).on(t.ID.eq(asked.key)).where(t.FANDOM.isNotNull)
            }
        return query.fetch().associate { it.value1()!! to it.value2()!! }
    }

    /** The tags [ids] put in the [group]. */
    fun setGroup(ids: Collection<Long>, group: String) {
        ids.distinct().chunked(BATCH).forEach { chunk ->
            db.update(NORMALIZED_TAG)
                .set(NORMALIZED_TAG.TAG_GROUP, group)
                .where(NORMALIZED_TAG.ID.`in`(chunk))
                .execute()
        }
    }

    /** The tags [ids] made of the [universe]; general of none. */
    fun setUniverse(ids: Collection<Long>, universe: Long?) {
        ids.distinct().chunked(BATCH).forEach { chunk ->
            db.update(NORMALIZED_TAG)
                .set(NORMALIZED_TAG.FANDOM, universe)
                .where(NORMALIZED_TAG.ID.`in`(chunk))
                .execute()
        }
    }

    /** Whether the universe [id] is. */
    fun universeExists(id: Long): Boolean = db.fetchExists(FANDOM, FANDOM.ID.eq(id))

    /** Of the universes [ids], those some tag is of: by the index of the tags' universes. */
    fun tagged(ids: Collection<Long>): Set<Long> =
        ids.distinct().chunked(BATCH).flatMapTo(HashSet()) { chunk ->
            db.selectDistinct(NORMALIZED_TAG.FANDOM)
                .from(NORMALIZED_TAG)
                .where(NORMALIZED_TAG.FANDOM.`in`(chunk))
                .fetch {
                    it.value1()!!
                }
        }

    /** The tags of the universe [from], merged into [into], made of it. */
    fun universeMerged(from: Long, into: Long) {
        db.update(NORMALIZED_TAG).set(NORMALIZED_TAG.FANDOM, into).where(NORMALIZED_TAG.FANDOM.eq(from)).execute()
    }

    private companion object {
        /** The groups read at most: the whole list, a few dozen. */
        const val GROUPS_AT_MOST = 100

        /** The tags written by one statement at most: a list of keys in a query, not a meaning. */
        const val BATCH = 1000
    }
}
