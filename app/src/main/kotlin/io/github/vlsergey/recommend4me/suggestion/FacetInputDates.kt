package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.database.model.tables.references.FACET_SUGGESTER
import io.github.vlsergey.recommend4me.database.oneOf
import java.time.Instant
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * THE DATES A FACET'S MODEL IS JUDGED CURRENT BY (#22; owner, 2026-11-27: "every task that has inputs remembers the
 * date of the inputs it was run for"), kept in the model's own row: up to when the model holds every input it reads
 * ([held]), when the user's word on the facet last changed ([answered]) and which pass last changed its output for the
 * rest of the chain. Only a completed walk advances the input date. No event erases it.
 */
class FacetInputDates(private val db: DSLContext, private val source: String) {
    /** Read the source's chain together, without the fitted weights. */
    fun of(facets: Collection<String>): Map<String, FacetInputs> {
        if (facets.isEmpty()) return emptyMap()
        val s = FACET_SUGGESTER
        return db.select(s.FACET, s.SUGGESTER, s.INPUTS_AT, s.ANSWERED_AT, s.OUTPUT_AT, s.ANEW_FITTED_AT)
            .from(s)
            .where(s.SOURCE.eq(source), s.FACET.oneOf(facets))
            .fetchMap(
                { it.value1()!! },
                { FacetInputs(it.value2()!!, it.value3(), it.value4(), it.value5(), it.value6()) },
            )
    }

    /** The user's word on the [facet] changed [at]: an answer said or taken back. */
    fun answered(facet: String, at: Instant) {
        val date = DSL.inline(at)
        val answered = FACET_SUGGESTER.ANSWERED_AT
        db.update(FACET_SUGGESTER)
            .set(answered, DSL.greatest(DSL.coalesce(answered, date), date))
            .where(FACET_SUGGESTER.SOURCE.eq(source), FACET_SUGGESTER.FACET.eq(facet))
            .execute()
    }

    /** The [facet] read its inputs as of [at]. Date its output by the same snapshot only if it [changed]. */
    fun held(facet: String, at: Instant, changed: Boolean) {
        val s = FACET_SUGGESTER
        db.update(s)
            .set(s.INPUTS_AT, at)
            .set(s.OUTPUT_AT, if (changed) DSL.inline(at) else s.OUTPUT_AT)
            .where(s.SOURCE.eq(source), s.FACET.eq(facet))
            .execute()
    }

    /**
     * The user asked [at] for the [facet]'s model to be fitted anew ([FacetRefits.searchAnew]): it waits till it is
     * ([fittedAnew]); false of a facet of no model kept.
     */
    fun askedAnew(facet: String, at: Instant): Boolean =
        db.update(FACET_SUGGESTER)
            .set(FACET_SUGGESTER.ANEW_ASKED_AT, at)
            .where(FACET_SUGGESTER.SOURCE.eq(source), FACET_SUGGESTER.FACET.eq(facet))
            .execute() > 0

    /** The facet whose model waits longest to be fitted anew ([askedAnew]); none of none. */
    fun anewWaiting(): String? =
        db.select(FACET_SUGGESTER.FACET)
            .from(FACET_SUGGESTER)
            .where(FACET_SUGGESTER.SOURCE.eq(source), FACET_SUGGESTER.ANEW_WAITS.isNotNull)
            .orderBy(FACET_SUGGESTER.ANEW_WAITS.asc())
            .limit(1)
            .fetchOne(FACET_SUGGESTER.FACET)

    /** Whether the [facet]'s model waits to be fitted anew ([askedAnew]) or is being fitted anew. */
    fun anewWaits(facet: String): Boolean =
        db.fetchExists(
            FACET_SUGGESTER,
            FACET_SUGGESTER.SOURCE.eq(source),
            FACET_SUGGESTER.FACET.eq(facet),
            FACET_SUGGESTER.ANEW_WAITS.isNotNull,
        )

    /** The [facet]'s model fitted anew of what the user asked till [at]. */
    fun fittedAnew(facet: String, at: Instant) {
        db.update(FACET_SUGGESTER)
            .set(FACET_SUGGESTER.ANEW_FITTED_AT, at)
            .where(FACET_SUGGESTER.SOURCE.eq(source), FACET_SUGGESTER.FACET.eq(facet))
            .execute()
    }
}

/**
 * The dates of a facet's model ([FacetInputDates]): of the [suggester], holding every input it reads as they were
 * [inputsAt], the user's word on the facet changed last [answeredAt], its model or cutoff changed last [outputAt].
 */
class FacetInputs(
    private val suggester: String,
    private val inputsAt: Instant?,
    private val answeredAt: Instant?,
    val outputAt: Instant?,
    private val anewAt: Instant? = null,
) {
    /** A stopped pass may have saved the model before notifying the list. Manual fits notify it immediately. */
    fun unreportedSince(completed: Instant?): Boolean =
        outputAt != null && outputAt != anewAt && (completed == null || outputAt > completed)

    /** A preceding model from the same pass was already read. An answer concurrent with the read is still due. */
    fun current(suggester: String, works: Instant?, dictionary: Instant?, preceding: Instant?): Boolean {
        if (this.suggester != suggester || inputsAt == null) return false
        return listOfNotNull(answeredAt, works, dictionary).all { it < inputsAt } &&
            (preceding == null || preceding <= inputsAt)
    }
}
