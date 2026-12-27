package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.database.AskedKeys
import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.FANDOM
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.FANDOM_SITE
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.NORMALIZED_TAG
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.NORMALIZED_TAG_UNIVERSE
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.SITE_TAG
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.SITE_TAG_FANDOM
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.TAG_GROUP
import io.github.vlsergey.recommend4me.database.oneOf
import org.jooq.DSLContext
import org.jooq.Record1
import org.jooq.Select
import org.jooq.impl.DSL

/** A group of the tags: its key, its place in the order shown, whether a work not graded hides its tags. */
class TagGroupRow(val key: String, val position: Int, val spoiler: Boolean)

/**
 * A universe a tag is of, and who said so: bound by hand ([byHand]) — by the owner, or by the AI agent [agent] —, the
 * site's [variants] by the fandoms the site states for each one.
 */
class TagUniverseSaid(val universe: Long, val byHand: Boolean, val agent: String?, val variants: List<SiteTagRef>)

/**
 * What sort a tag is: its group, the universes it is of — none of a general tag —, and the AI agent that made it
 * ([agent]), while the owner has said nothing of it — none of the owner's or a site's.
 */
class TagSort(val group: String, val universes: List<TagUniverseSaid>, val agent: String?) {
    /** The universes it is of, whoever said them. */
    val universeIds: List<Long>
        get() = universes.map { it.universe }
}

/**
 * THE GROUP AND THE UNIVERSES OF EVERY TAG, in the user's dictionaries ([db]) (docs/tagging.md, sections 2 and 3): the
 * groups one list for the whole application, a tag in "misc" till it is sorted; a tag of universes offered to the works
 * of those universes alone. A tag is of several universes (owner, 2026-12-09), each said by someone: by hand — the
 * owner's or an AI agent's word, kept with who said it ([TagHandUniverses]) — or by a site — of the fandoms the site
 * says a site's tag of it is of ([SiteTagFandoms]), bound to the universe: read so, never copied, a fandom bound anew
 * taking its tags with it.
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
     * The group, the universes and the agent that made each of the tags [which] asks for: of some by their keys, joined
     * to them by the index; of every one, read whole.
     */
    fun of(which: Which<Long>): Map<Long, TagSort> {
        val t = NORMALIZED_TAG
        val keys = which.keysOr("the group and the universes of every tag")
        val query =
            if (keys == null) db.select(t.ID, t.TAG_GROUP, t.SAID_BY).from(t)
            else {
                if (keys.isEmpty()) return emptyMap()
                val asked = AskedKeys.numbers(keys)
                db.select(t.ID, t.TAG_GROUP, t.SAID_BY).from(asked.table).join(t).on(t.ID.eq(asked.key))
            }
        val said = saidOf(keys)
        return query.fetch().associate { r ->
            val id = r.value1()!!
            id to TagSort(r.value2()!!, said[id].orEmpty(), r.value3())
        }
    }

    /**
     * The group of each of the tags [keys], by their keys joined to them by the index — of the values of a model kept,
     * offered by their groups ([io.github.vlsergey.recommend4me.suggestion.ModelValues.OFFERED]): their group alone, no
     * universe read; a tag not in the dictionary has none.
     */
    fun groupsOf(keys: Collection<Long>): Map<Long, String> {
        if (keys.isEmpty()) return emptyMap()
        val t = NORMALIZED_TAG
        val asked = AskedKeys.numbers(keys)
        return db.select(t.ID, t.TAG_GROUP).from(asked.table).join(t).on(t.ID.eq(asked.key)).fetch().associate {
            it.value1()!! to it.value2()!!
        }
    }

    /**
     * Of the tags [which] asks for, the universes of each that is of any, whoever said them — by their keys, or of
     * every tag of a universe: tag to its universes.
     */
    fun universesOf(which: Which<Long>): Map<Long, Set<Long>> =
        saidOf(which.keysOr("the universes of every tag of one")).mapValues { (_, said) ->
            said.mapTo(HashSet()) { it.universe }
        }

    /** Of the tags [keys] — of every one, null —, the universes said of each that is of any, and who said them. */
    private fun saidOf(keys: Collection<Long>?): Map<Long, List<TagUniverseSaid>> {
        if (keys != null && keys.isEmpty()) return emptyMap()
        // Bound by hand: its universe and who bound it, of every tag
        val hand =
            TagHandUniverses(db)
                .of(keys)
                .groupBy { it.tag }
                .mapValues { (_, its) -> its.associate { it.universe to it.agent } }
        val sites = bySites(keys).groupBy { it.first }
        return (hand.keys + sites.keys).associateWith { tag ->
            val its = hand[tag].orEmpty()
            val said = sites[tag].orEmpty().groupBy({ it.second }, { it.third })
            (its.keys + said.keys).sorted().map { u ->
                TagUniverseSaid(u, u in its, its[u], said[u].orEmpty().distinct())
            }
        }
    }

    /**
     * The universes the tags [keys] — every one, null — are of by the sites: of each site's tag bound to one, the
     * fandoms the site says it is of, bound to a universe: normalized tag, universe, site's tag.
     */
    private fun bySites(keys: Collection<Long>?): List<Triple<Long, Long, SiteTagRef>> {
        val s = SITE_TAG
        val f = SITE_TAG_FANDOM
        val b = FANDOM_SITE
        val from =
            if (keys == null) db.select(s.NORMALIZED, b.FANDOM, s.SOURCE, s.TAG).from(s)
            else {
                val asked = AskedKeys.numbers(keys)
                db.select(s.NORMALIZED, b.FANDOM, s.SOURCE, s.TAG)
                    .from(asked.table)
                    .join(s)
                    .on(s.NORMALIZED.eq(asked.key))
            }
        return from
            .join(f)
            .on(f.SOURCE.eq(s.SOURCE), f.TAG.eq(s.TAG))
            .join(b)
            .on(b.SOURCE.eq(f.SOURCE), b.SITE_KEY.eq(f.FANDOM))
            .fetch { Triple(it.value1()!!, it.value2()!!, SiteTagRef(it.value3()!!, it.value4()!!)) }
    }

    /** The tags [ids] put in the [group]. */
    fun setGroup(ids: Collection<Long>, group: String) {
        ids.distinct().chunked(BATCH).forEach { chunk ->
            db.update(NORMALIZED_TAG)
                .set(NORMALIZED_TAG.TAG_GROUP, group)
                .where(NORMALIZED_TAG.ID.oneOf(chunk))
                .execute()
        }
    }

    /** Whether the universe [id] is. */
    fun universeExists(id: Long): Boolean = db.fetchExists(FANDOM, FANDOM.ID.eq(id))

    private companion object {
        /** The groups read at most: the whole list, a few dozen. */
        const val GROUPS_AT_MOST = 100

        /** The tags written by one statement at most: a list of keys in a query, not a meaning. */
        const val BATCH = 1000
    }
}

/**
 * The tags of the [universe], whoever said it — bound to it by hand, or of a site's tag of a fandom bound to it —: by
 * the index of the tags' universes and of the sites' fandoms, for a filter of the database.
 */
internal fun tagsOfUniverse(universe: Long): Select<Record1<Long?>> {
    val s = SITE_TAG
    val f = SITE_TAG_FANDOM
    val b = FANDOM_SITE
    val u = NORMALIZED_TAG_UNIVERSE
    return DSL.select(u.TAG)
        .from(u)
        .where(u.UNIVERSE.eq(universe))
        .union(
            DSL.select(s.NORMALIZED)
                .from(b)
                .join(f)
                .on(f.SOURCE.eq(b.SOURCE), f.FANDOM.eq(b.SITE_KEY))
                .join(s)
                .on(s.SOURCE.eq(f.SOURCE), s.TAG.eq(f.TAG))
                .where(b.FANDOM.eq(universe))
        )
}
