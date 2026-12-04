package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.UNIVERSE
import java.time.Instant
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * THE ENTRIES OF THE CATALOGUES ASKED AGAIN AFTER A START: those asked in other languages or for other statements than
 * now ([askedOtherwise]), and those the catalogue did not answer of, kept with when and why ([failed]) and asked again
 * a day later, never at every start (#16).
 */
internal class EntriesAskedAgain(private val db: DSLContext) {

    /**
     * The entries of the [catalogue] asked of it in other languages than [languages] — or before they were kept — or
     * for other statements of their characters than [properties]: chosen in the database, by what is kept of how each
     * was asked. Of those the catalogue did not answer of, those it failed on before [failedBefore] alone (#16).
     */
    fun askedOtherwise(
        catalogue: String,
        languages: List<String>,
        properties: Set<String>,
        failedBefore: Instant,
    ): List<UniverseKey> =
        db.select(UNIVERSE.CATALOGUE, UNIVERSE.UNIVERSE_ID)
            .from(UNIVERSE)
            .where(
                UNIVERSE.CATALOGUE.eq(catalogue),
                DSL.coalesce(UNIVERSE.LANGUAGES, "")
                    .ne(languages.joinToString(","))
                    .or(DSL.coalesce(UNIVERSE.PROPERTIES, "").ne(properties.sorted().joinToString(","))),
                UNIVERSE.FAILED_AT.isNull.or(UNIVERSE.FAILED_AT.lt(failedBefore)),
            )
            .fetch { UniverseKey(it.value1()!!, it.value2()!!) }

    /** The catalogue did not answer of the entry [key] [now], for the reason [failure]: kept with it. */
    fun failed(key: UniverseKey, now: Instant, failure: String) {
        db.update(UNIVERSE)
            .set(UNIVERSE.FAILED_AT, now)
            .set(UNIVERSE.FAILURE, failure.take(FAILURE_WIDTH))
            .where(UNIVERSE.CATALOGUE.eq(key.catalogue), UNIVERSE.UNIVERSE_ID.eq(key.id))
            .execute()
    }

    private companion object {
        /** The width of the column of why it failed (VARCHAR(2000)): a longer reason is cut. */
        const val FAILURE_WIDTH = 2000
    }
}
