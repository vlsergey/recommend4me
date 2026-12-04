package io.github.vlsergey.recommend4me.comparison

import io.github.vlsergey.recommend4me.api.model.TaskKind
import io.github.vlsergey.recommend4me.database.model.tables.references.COMPARISON
import org.jooq.DSLContext

/**
 * THE COMPARISONS OF THE PAGE OF THE MODELS KEPT in the model database of a type (#75; owner, 2026-12-04): of every
 * kind of comparison and of what it compares, the last one started, as the page shows it — its JSON of the API —,
 * written as it goes: the last measuring outlives a restart.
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
}
