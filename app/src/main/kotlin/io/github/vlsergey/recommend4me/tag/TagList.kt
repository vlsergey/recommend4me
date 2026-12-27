package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.NORMALIZED_TAG
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.NORMALIZED_TAG_ENTRY
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.SITE_TAG
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.TAG_ENTRY_TEXT
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.TAG_STAT
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * What the list of the tags is asked for: [query] — of a name of theirs on a site, the user's, the one worked out or of
 * an entry's, any case; [with] — the sites a tag is used on and the catalogues it is bound to an entry of, every one;
 * [without] — none of them; [ignored] — the tags the user ignores alone, or those not; either when null; [group] — the
 * tags of the group alone; [universe] — of the universe alone.
 */
data class TagFilter(
    val query: String? = null,
    val with: Set<String> = emptySet(),
    val without: Set<String> = emptySet(),
    val ignored: Boolean? = null,
    val group: String? = null,
    val universe: Long? = null,
)

/**
 * THE LIST OF THE TAGS, A PAGE AT A TIME CHOSEN IN THE DATABASE: the tags the [TagFilter] asks for, the most works as
 * last counted first, then by the name they are shown by — the user's, else the one worked out — and their number; its
 * filter, its order and its limit in SQL, the total counted by the same filter. Never every tag read and named to show
 * a page of them.
 */
class TagList(private val db: DSLContext) {

    /** The numbers of the tags of the page of [filter] — [limit] from the [offset] —, in its order. */
    fun page(filter: TagFilter, offset: Int, limit: Int): List<Long> {
        val t = NORMALIZED_TAG
        val s = TAG_STAT
        return db.select(t.ID)
            .from(t)
            .leftJoin(s)
            .on(s.TAG.eq(t.ID))
            .where(conditionOf(filter))
            .orderBy(
                DSL.coalesce(s.WORKS, 0).desc(),
                DSL.lower(DSL.coalesce(t.NAME, s.CALCULATED_NAME, DSL.inline(""))),
                t.ID,
            )
            .offset(offset)
            .limit(limit)
            .fetch { it.value1()!! }
    }

    /** The numbers of every tag the [filter] asks for, in no order. */
    fun ids(filter: TagFilter): Set<Long> =
        db.select(NORMALIZED_TAG.ID).from(NORMALIZED_TAG).where(conditionOf(filter)).fetchSet { it.value1()!! }

    /** How many tags the [filter] asks for: counted in the database. */
    fun count(filter: TagFilter): Int =
        db.selectCount().from(NORMALIZED_TAG).where(conditionOf(filter)).fetchOne(0, Int::class.java)!!

    private fun conditionOf(filter: TagFilter): Condition {
        val ignored = filter.ignored?.let { NORMALIZED_TAG.IGNORED.eq(it) } ?: DSL.noCondition()
        val with = filter.with.map(::from).fold(DSL.noCondition(), Condition::and)
        val without = filter.without.map { from(it).not() }.fold(DSL.noCondition(), Condition::and)
        val wanted = filter.query?.trim()?.takeIf { it.isNotEmpty() }?.let(::named) ?: DSL.noCondition()
        val group = filter.group?.let { NORMALIZED_TAG.TAG_GROUP.eq(it) } ?: DSL.noCondition()
        val universe = filter.universe?.let { NORMALIZED_TAG.ID.`in`(tagsOfUniverse(it)) } ?: DSL.noCondition()
        return ignored.and(with).and(without).and(wanted).and(group).and(universe)
    }

    /** A tag used on the site [source] or bound to an entry of the catalogue of that id. */
    private fun from(source: String): Condition =
        DSL.exists(
                DSL.selectOne()
                    .from(SITE_TAG)
                    .where(SITE_TAG.NORMALIZED.eq(NORMALIZED_TAG.ID), SITE_TAG.SOURCE.eq(source))
            )
            .or(
                DSL.exists(
                    DSL.selectOne()
                        .from(NORMALIZED_TAG_ENTRY)
                        .where(
                            NORMALIZED_TAG_ENTRY.TAG.eq(NORMALIZED_TAG.ID),
                            NORMALIZED_TAG_ENTRY.CATALOGUE.eq(source),
                        )
                )
            )

    /**
     * A tag of a name holding [query], any case: the user's, the one worked out, a site's — of a site's tag of no name
     * kept, its key —, an entry's in any language, a label or an alias. Search each set of names once. Correlated
     * EXISTS probes the sites and entries again for every candidate tag, even for a word that matches nothing.
     * Membership by ID counts a tag once however many of its names match.
     */
    private fun named(query: String): Condition {
        val e = NORMALIZED_TAG_ENTRY
        val x = TAG_ENTRY_TEXT
        val t = NORMALIZED_TAG
        val s = TAG_STAT
        val explicit = DSL.select(t.ID).from(t).where(t.NAME.containsIgnoreCase(query))
        val calculated = DSL.select(s.TAG).from(s).where(s.CALCULATED_NAME.containsIgnoreCase(query))
        val site =
            DSL.select(SITE_TAG.NORMALIZED)
                .from(SITE_TAG)
                .where(DSL.coalesce(SITE_TAG.NAME, SITE_TAG.TAG).containsIgnoreCase(query))
        val entry =
            DSL.select(e.TAG)
                .from(x)
                .join(e)
                .on(x.CATALOGUE.eq(e.CATALOGUE), x.ENTRY.eq(e.ENTRY))
                .where(x.TEXT.containsIgnoreCase(query))
        // H2 can reuse the result of a SELECT inside IN. A bare UNION there runs again for each match.
        val matches = explicit.unionAll(calculated).unionAll(site).unionAll(entry).asTable("matches")
        return t.ID.`in`(DSL.select(matches.field(t.ID)!!).from(matches))
    }
}
