package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.FANDOM
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.FANDOM_ENTRY
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.FANDOM_SITE
import io.github.vlsergey.recommend4me.database.oneOf
import java.math.BigDecimal
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * What the list of the universes is asked for: of the [values] alone when given; [named] — the universes of a name
 * holding the line asked, found before ([UniverseViews]); [characters] and [entries] — whose characters are read, bound
 * to an entry of a catalogue, or not; [with] — of a fandom of every one of these sites; [without] — of none of them.
 */
data class UniverseFilter(
    val values: Set<Long>? = null,
    val named: Set<Long>? = null,
    val characters: Boolean? = null,
    val entries: Boolean? = null,
    val with: Set<String> = emptySet(),
    val without: Set<String> = emptySet(),
)

/**
 * THE LIST OF THE UNIVERSES, A PAGE AT A TIME CHOSEN IN THE DATABASE: the universes the [UniverseFilter] asks for, the
 * most works of their sites' fandoms first — one of a fandom not counted yet after them —, then by the name shown, then
 * by the number; the total counted by the same filter. Never every universe read and described to show a page.
 */
class UniverseList(private val db: DSLContext) {

    /** The numbers of the universes of the page of [filter] — [limit] from the [offset] —, in its order. */
    fun page(filter: UniverseFilter, offset: Int, limit: Int): List<Long> {
        val s = FANDOM_SITE.`as`("counted")
        val uncounted = DSL.sum(DSL.`when`(s.FANDOM.isNotNull.and(s.WORKS.isNull), 1).otherwise(0))
        // Of a fandom not counted yet, none: never a sum it does not know ([FandomSiteWorks]); of no fandom, nought
        val works =
            DSL.`when`(uncounted.gt(BigDecimal.ZERO), DSL.inline(null, BigDecimal::class.java))
                .otherwise(DSL.coalesce(DSL.sum(s.WORKS), BigDecimal.ZERO))
        val name = DSL.lower(DSL.coalesce(FANDOM.NAME, FANDOM.SHOWN_NAME, FANDOM.CALCULATED_NAME, DSL.inline("")))
        return db.select(FANDOM.ID)
            .from(FANDOM)
            .leftJoin(s)
            .on(s.FANDOM.eq(FANDOM.ID))
            .where(conditionOf(filter))
            .groupBy(FANDOM.ID, FANDOM.NAME, FANDOM.SHOWN_NAME, FANDOM.CALCULATED_NAME)
            .orderBy(works.desc().nullsLast(), name, FANDOM.ID)
            .offset(offset)
            .limit(limit)
            .fetch { it.value1()!! }
    }

    /** How many universes the [filter] asks for: counted in the database. */
    fun count(filter: UniverseFilter): Int =
        db.selectCount().from(FANDOM).where(conditionOf(filter)).fetchOne(0, Int::class.java)!!

    private fun conditionOf(filter: UniverseFilter): Condition =
        listOfNotNull(
                filter.values?.let { FANDOM.ID.oneOf(it) },
                filter.named?.let { FANDOM.ID.oneOf(it) },
                filter.characters?.let { FANDOM.CHARACTERS.eq(it) },
                filter.entries?.let { if (it) bound() else DSL.not(bound()) },
            )
            .plus(filter.with.map(::ofSite))
            .plus(filter.without.map { DSL.not(ofSite(it)) })
            .fold(DSL.noCondition(), Condition::and)

    private fun bound(): Condition =
        DSL.exists(DSL.selectOne().from(FANDOM_ENTRY).where(FANDOM_ENTRY.FANDOM.eq(FANDOM.ID)))

    private fun ofSite(source: String): Condition =
        DSL.exists(
            DSL.selectOne().from(FANDOM_SITE).where(FANDOM_SITE.FANDOM.eq(FANDOM.ID), FANDOM_SITE.SOURCE.eq(source))
        )
}
