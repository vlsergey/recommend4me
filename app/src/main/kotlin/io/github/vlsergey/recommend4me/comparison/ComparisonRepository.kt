package io.github.vlsergey.recommend4me.comparison

import io.github.vlsergey.recommend4me.api.model.TaskKind
import io.github.vlsergey.recommend4me.database.model.tables.references.COMPARISON
import java.time.Instant
import org.jooq.DSLContext

/**
 * THE COMPARISONS OF THE PAGE OF THE MODELS KEPT in the model database of a type (#75; owner, 2026-12-04): of every
 * kind of comparison and of what it compares, the last one started, as the page shows it — its JSON of the API —,
 * written as it goes: the last measuring outlives a restart. A comparison of one of many things (the methods of a
 * facet) keeps when it was asked for and when it was compared, and waits between the two ([waiting]).
 */
class ComparisonRepository(private val db: DSLContext) {

    /** The comparison of the [kind] of [what] as the page shows it ([shown]), in place of the one before. */
    fun keep(kind: TaskKind, what: String, shown: String) {
        db.insertInto(COMPARISON)
            .set(COMPARISON.KIND, kind.name)
            .set(COMPARISON.OF_WHAT, what)
            .set(COMPARISON.SHOWN, shown)
            .onDuplicateKeyUpdate()
            .set(COMPARISON.SHOWN, shown)
            .execute()
    }

    /** The comparison of the [kind] of [what] last kept, as the page shows it; null of one never started. */
    fun shown(kind: TaskKind, what: String): String? =
        db.select(COMPARISON.SHOWN)
            .from(COMPARISON)
            .where(COMPARISON.KIND.eq(kind.name), COMPARISON.OF_WHAT.eq(what))
            .fetchOne(COMPARISON.SHOWN)

    /** The comparison of the [kind] of [what] asked for [at], as it is [shown] then: it waits to be compared. */
    fun asked(kind: TaskKind, what: String, shown: String, at: Instant) {
        db.insertInto(COMPARISON)
            .set(COMPARISON.KIND, kind.name)
            .set(COMPARISON.OF_WHAT, what)
            .set(COMPARISON.SHOWN, shown)
            .set(COMPARISON.ASKED_AT, at)
            .onDuplicateKeyUpdate()
            .set(COMPARISON.SHOWN, shown)
            .set(COMPARISON.ASKED_AT, at)
            .execute()
    }

    /** The comparison of the [kind] of [what] compared as it was asked for [at]. */
    fun compared(kind: TaskKind, what: String, at: Instant) {
        db.update(COMPARISON)
            .set(COMPARISON.COMPARED_AT, at)
            .where(COMPARISON.KIND.eq(kind.name), COMPARISON.OF_WHAT.eq(what))
            .execute()
    }

    /**
     * Of the comparisons of the [kind] of what begins with [prefix], the one waiting longest, and when it was asked.
     */
    fun waiting(kind: TaskKind, prefix: String): Pair<String, Instant>? =
        db.select(COMPARISON.OF_WHAT, COMPARISON.COMPARING_WAITS)
            .from(COMPARISON)
            .where(
                COMPARISON.KIND.eq(kind.name),
                COMPARISON.COMPARING_WAITS.isNotNull,
                COMPARISON.OF_WHAT.startsWith(prefix),
            )
            .orderBy(COMPARISON.COMPARING_WAITS.asc())
            .limit(1)
            .fetchOne { it.value1()!! to it.value2()!! }

    /** Whether the comparison of the [kind] of [what] waits to be compared ([asked]) or is being compared. */
    fun waits(kind: TaskKind, what: String): Boolean =
        db.fetchExists(
            COMPARISON,
            COMPARISON.KIND.eq(kind.name),
            COMPARISON.OF_WHAT.eq(what),
            COMPARISON.COMPARING_WAITS.isNotNull,
        )
}
