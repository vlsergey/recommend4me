package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.database.model.tables.references.FACET_SUGGESTER
import io.github.vlsergey.recommend4me.database.oneOf
import java.time.Instant
import org.jooq.DSLContext

/**
 * THE DATES A FACET'S MODEL IS JUDGED CURRENT BY (#22; owner, 2026-11-27: "every task that has inputs remembers the
 * date of the inputs it was run for"), kept in the model's own row: up to when the model holds every input it reads
 * ([held]), and when the user's word on the facet last changed ([answered]). A pass over the facets of a source fits a
 * facet again only when it is not current ([FacetInputs.current]); what is dated of no facet alone — a dictionary
 * changed, the site's data of a hundredth of the works the models learn of — makes every facet to be fitted again
 * ([forget]).
 */
class FacetInputDates(private val db: DSLContext, private val source: String) {
    /** The dates of the [facet]'s model; none of a facet of no model kept. */
    fun of(facet: String): FacetInputs? {
        val s = FACET_SUGGESTER
        return db.select(s.SUGGESTER, s.INPUTS_AT, s.ANSWERED_AT)
            .from(s)
            .where(s.SOURCE.eq(source), s.FACET.eq(facet))
            .fetchOne { FacetInputs(it.value1()!!, it.value2(), it.value3()) }
    }

    /** The user's word on the [facet] changed [at]: an answer said or taken back. */
    fun answered(facet: String, at: Instant) {
        db.update(FACET_SUGGESTER)
            .set(FACET_SUGGESTER.ANSWERED_AT, at)
            .where(FACET_SUGGESTER.SOURCE.eq(source), FACET_SUGGESTER.FACET.eq(facet))
            .execute()
    }

    /** The [facet]'s model holds every input it reads as they were [at]: a pass over it done. */
    fun held(facet: String, at: Instant) {
        db.update(FACET_SUGGESTER)
            .set(FACET_SUGGESTER.INPUTS_AT, at)
            .where(FACET_SUGGESTER.SOURCE.eq(source), FACET_SUGGESTER.FACET.eq(facet))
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

    /** The models of the [facets] fitted again at the next pass, whatever their dates: their inputs held of none. */
    fun forget(facets: Collection<String>) {
        if (facets.isEmpty()) return
        db.update(FACET_SUGGESTER)
            .setNull(FACET_SUGGESTER.INPUTS_AT)
            .where(FACET_SUGGESTER.SOURCE.eq(source), FACET_SUGGESTER.FACET.oneOf(facets))
            .execute()
    }
}

/**
 * The dates of a facet's model ([FacetInputDates]): of the [suggester], holding every input it reads as they were
 * [inputsAt] — none of a model to be fitted again —, the user's word on the facet changed last [answeredAt].
 */
class FacetInputs(private val suggester: String, private val inputsAt: Instant?, private val answeredAt: Instant?) {
    /**
     * Whether the model is current: of the [suggester] chosen now, holding its inputs, the user's word on the facet
     * changed before they were read — an answer of the same moment taken for a later one.
     */
    fun current(suggester: String): Boolean =
        this.suggester == suggester && inputsAt != null && (answeredAt == null || answeredAt.isBefore(inputsAt))
}
