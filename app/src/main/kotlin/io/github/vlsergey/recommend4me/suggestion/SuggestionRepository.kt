package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.database.WholeKeys
import io.github.vlsergey.recommend4me.database.model.tables.references.FACET_SUGGESTER
import io.github.vlsergey.recommend4me.database.source.tables.references.FACET_VALUE_VECTOR
import io.github.vlsergey.recommend4me.textvector.VectorsByEncoder
import io.github.vlsergey.recommend4me.vector.ByteVectors
import java.time.Instant
import org.jooq.DSLContext
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper

/**
 * The fitted state of a facet's suggester, the fingerprint of the whole facet it was fitted on, and the values it
 * chooses from ([values]: empty of a state fitted before they were kept).
 */
class StoredSuggester(
    val suggester: String,
    private val fittedAt: Instant,
    val basis: Long,
    val content: ByteArray,
    val values: List<String>,
)

/**
 * A facet's model as a work read is scored by ([FittedSuggester.model]): of the [suggester], of the values [values] in
 * their order.
 */
class KeptScoring(
    val suggester: String,
    val values: List<String>,
    val bytes: ByteArray,
    /**
     * How its chances are made true to the user's answers, and its cutoff; null of a facet learnt of no answer, or of
     * one kept in another format ([unread]).
     */
    val calibration: Calibration?,
    /** Whether a calibration is kept that this version of the application does not read ([Calibration.unpack]). */
    val unread: Boolean,
)

/**
 * How a facet's suggester was fitted: what it tried and chose ([FitReport]), how long it took, how many items and
 * values it learnt from.
 */
class SuggesterFit(val report: FitReport?, val millis: Long, val items: Int, val values: Int)

/**
 * A facet's suggester as the page of the models shows it: which, when fitted, how; [fit] none of one fitted before it
 * was kept.
 */
class SuggesterStatus(val facet: String, private val suggester: String, val fittedAt: Instant, val fit: SuggesterFit?)

/**
 * The chance of a value of an item's facet: one the item had when worked out ([had]), or one it lacked. [draftedFrom]:
 * the value is a draft of the layer ([LayerDraft][io.github.vlsergey.recommend4me.universe.LayerDraft]), read from this
 * value of the site — the work is given it whatever the model's chance (1 when the model has none). Made when the work
 * is read, never kept ([FacetSuggestions.chances]).
 */
data class Chance(
    private val itemId: Long,
    private val facet: String,
    val key: String,
    val had: Boolean,
    val chance: Double,
    val draftedFrom: String? = null,
    /**
     * Whether the value is likely: of a facet calibrated, its [chance] at the facet's cutoff or above
     * ([Calibration.likely]); else more likely than not.
     */
    val likely: Boolean = chance > ModelValues.LIKELY,
) {
    val drafted: Boolean
        get() = draftedFrom != null
}

/**
 * THE MODELS OF ONE SOURCE'S FACETS, in the model database of its content type: the fitted suggester of every facet and
 * the values it chooses from. The chances of the works are not kept: they are made of these when the works are read
 * ([FacetSuggestions.chances]).
 */
class SuggestionRepository(private val db: DSLContext, private val source: String) {

    /** The facet's suggester as fitted: its columns alone, not its scoring and its report read for nothing. */
    fun suggester(facet: String): StoredSuggester? {
        val s = FACET_SUGGESTER
        return db.select(s.SUGGESTER, s.FITTED_AT, s.BASIS, s.CONTENT, s.VALUE_KEYS)
            .from(s)
            .where(s.SOURCE.eq(source), s.FACET.eq(facet))
            .fetchOne {
                StoredSuggester(
                    it.value1()!!,
                    it.value2()!!,
                    it.value3()!!,
                    it.value4()!!,
                    it.value5()?.split(LINE)?.filter { k -> k.isNotEmpty() }.orEmpty(),
                )
            }
    }

    fun saveSuggester(
        facet: String,
        suggester: String,
        fittedAt: Instant,
        basis: Long,
        content: ByteArray,
        values: List<String>,
        scoring: ByteArray?,
        fit: SuggesterFit,
        calibration: Calibration? = null,
    ) {
        val s = FACET_SUGGESTER
        val report = fit.report?.let(FitReports::toJson)
        val keys = values.joinToString(LINE)
        val calibrated = calibration?.pack()
        db.insertInto(s)
            .set(s.SOURCE, source)
            .set(s.FACET, facet)
            .set(s.SUGGESTER, suggester)
            .set(s.FITTED_AT, fittedAt)
            .set(s.BASIS, basis)
            .set(s.CONTENT, content)
            .set(s.VALUE_KEYS, keys)
            .set(s.SCORING, scoring)
            .set(s.REPORT, report)
            .set(s.FIT_MILLIS, fit.millis)
            .set(s.ITEMS, fit.items)
            .set(s.VALUE_COUNT, fit.values)
            .set(s.CALIBRATION, calibrated)
            .onDuplicateKeyUpdate()
            .set(s.SUGGESTER, suggester)
            .set(s.FITTED_AT, fittedAt)
            .set(s.BASIS, basis)
            .set(s.CONTENT, content)
            .set(s.VALUE_KEYS, keys)
            .set(s.SCORING, scoring)
            .set(s.REPORT, report)
            .set(s.FIT_MILLIS, fit.millis)
            .set(s.ITEMS, fit.items)
            .set(s.VALUE_COUNT, fit.values)
            .set(s.CALIBRATION, calibrated)
            .execute()
    }

    /** The facet's calibration kept anew: its cutoff worked out of a pass over every work ([OpenChances.balanced]). */
    fun keepCalibration(facet: String, calibration: Calibration) {
        db.update(FACET_SUGGESTER)
            .set(FACET_SUGGESTER.CALIBRATION, calibration.pack())
            .where(FACET_SUGGESTER.SOURCE.eq(source), FACET_SUGGESTER.FACET.eq(facet))
            .execute()
    }

    /**
     * The values the facet's model chooses from, and its scoring of them, kept beside a state fitted before they were.
     */
    fun keepValues(facet: String, values: List<String>, scoring: ByteArray?) {
        db.update(FACET_SUGGESTER)
            .set(FACET_SUGGESTER.VALUE_KEYS, values.joinToString(LINE))
            .set(FACET_SUGGESTER.SCORING, scoring)
            .where(FACET_SUGGESTER.SOURCE.eq(source), FACET_SUGGESTER.FACET.eq(facet))
            .execute()
    }

    /**
     * The facet's model as a work read is scored by: the scoring kept and the values it is of — not the state fitted,
     * not read for a page.
     */
    fun scoring(facet: String): KeptScoring? {
        val s = FACET_SUGGESTER
        return db.select(s.SUGGESTER, s.VALUE_KEYS, s.SCORING, s.CALIBRATION)
            .from(s)
            .where(s.SOURCE.eq(source), s.FACET.eq(facet), s.SCORING.isNotNull)
            .fetchOne {
                val calibration = it.value4()?.let(Calibration::unpack)
                KeptScoring(
                    it.value1()!!,
                    it.value2()?.split(LINE)?.filter { k -> k.isNotEmpty() }.orEmpty(),
                    it.value3()!!,
                    calibration,
                    it.value4() != null && calibration == null,
                )
            }
    }

    /**
     * The facets of the source whose calibration is kept in a format this version of the application does not read — of
     * an older one: fitted anew, its chances are the suggester's own.
     */
    fun unreadCalibrations(): List<String> {
        val s = FACET_SUGGESTER
        return db.select(s.FACET, s.CALIBRATION)
            .from(s)
            .where(s.SOURCE.eq(source), s.CALIBRATION.isNotNull)
            .fetch { r -> r.value1()!!.takeIf { Calibration.unpack(r.value2()!!) == null } }
            .filterNotNull()
    }

    /** Every facet's suggester of the source, without its weights. */
    fun suggesters(): List<SuggesterStatus> {
        val s = FACET_SUGGESTER
        return db.select(s.FACET, s.SUGGESTER, s.FITTED_AT, s.REPORT, s.FIT_MILLIS, s.ITEMS, s.VALUE_COUNT)
            .from(s)
            .where(s.SOURCE.eq(source))
            .fetch { r ->
                val fit =
                    r.value5()?.let { millis ->
                        SuggesterFit(r.value4()?.let(FitReports::fromJson), millis, r.value6() ?: 0, r.value7() ?: 0)
                    }
                SuggesterStatus(r.value1()!!, r.value2()!!, r.value3()!!, fit)
            }
    }

    /** Forgets the models of the facets the model no longer works on: those not in [facets]. */
    fun keepOnly(facets: Collection<String>) {
        db.deleteFrom(FACET_SUGGESTER)
            .where(FACET_SUGGESTER.SOURCE.eq(source), FACET_SUGGESTER.FACET.notIn(facets))
            .execute()
    }

    private companion object {
        /** The values of a facet kept one a line: a value's key has no line break. */
        const val LINE = "\n"

        const val BATCH = 1000
    }
}

/** The vectors of the names of facet values of one source, as queries, in its source database. */
class ValueNameRepository(private val db: DSLContext) : VectorsByEncoder {

    /**
     * The stored vectors of the facet's values [keys] by [encoder], with the hash of the name each was made of: by
     * their keys asked whole ([WholeKeys]) — of the facet and a list of values, H2 walks every vector of the facet.
     */
    fun of(facet: String, encoder: String, keys: Collection<String>): Map<String, Pair<String, FloatArray>> =
        keys.distinct().chunked(KEYS).fold(HashMap()) { out, chunk ->
            db.select(FACET_VALUE_VECTOR.VALUE_KEY, FACET_VALUE_VECTOR.NAME_HASH, FACET_VALUE_VECTOR.VEC)
                .from(FACET_VALUE_VECTOR)
                .where(
                    WholeKeys.of(FACET_VALUE_VECTOR.FACET, FACET_VALUE_VECTOR.VALUE_KEY, facet, chunk),
                    FACET_VALUE_VECTOR.ENCODER.eq(encoder),
                )
                .forEach { out[it.value1()!!] = it.value2()!! to ByteVectors.unpack(it.value3()!!) }
            out
        }

    private companion object {
        /** Keys asked for in one query. */
        const val KEYS = 1000

        /** The rows of the vectors streamed at a time ([forEach]): memory, not meaning. */
        const val FETCH = 2000

        /** The rows written in one batch ([save]): memory, not meaning. */
        const val BATCH = 1000

        /** The longest value key the table holds (`facet_value_vector.value_key VARCHAR(500)`). */
        const val KEY_LENGTH = 500
    }

    /**
     * Every stored vector of the facet's values by [encoder], streamed: (value key, hash of its name, vector) — none of
     * them kept here.
     */
    fun forEach(facet: String, encoder: String, action: (key: String, hash: String, vector: FloatArray) -> Unit) =
        db.select(FACET_VALUE_VECTOR.VALUE_KEY, FACET_VALUE_VECTOR.NAME_HASH, FACET_VALUE_VECTOR.VEC)
            .from(FACET_VALUE_VECTOR)
            .where(FACET_VALUE_VECTOR.FACET.eq(facet), FACET_VALUE_VECTOR.ENCODER.eq(encoder))
            .fetchSize(FETCH)
            .fetchLazy()
            .use { cursor ->
                cursor.forEach { action(it.value1()!!, it.value2()!!, ByteVectors.unpack(it.value3()!!)) }
            }

    /**
     * An encoder other than [encoder] some vector is kept by, found by the index of the encoders — those below it, then
     * those above: none when every vector is of it.
     */
    override fun otherEncoder(encoder: String): String? =
        db.select(FACET_VALUE_VECTOR.ENCODER)
            .from(FACET_VALUE_VECTOR)
            .where(FACET_VALUE_VECTOR.ENCODER.lt(encoder))
            .limit(1)
            .fetchOne()
            ?.value1()
            ?: db.select(FACET_VALUE_VECTOR.ENCODER)
                .from(FACET_VALUE_VECTOR)
                .where(FACET_VALUE_VECTOR.ENCODER.gt(encoder))
                .limit(1)
                .fetchOne()
                ?.value1()

    /** How many vectors are kept by the [encoder], counted by the index of the encoders. */
    override fun countOf(encoder: String): Int =
        db.fetchCount(FACET_VALUE_VECTOR, FACET_VALUE_VECTOR.ENCODER.eq(encoder))

    /**
     * At most [portion] vectors of the [encoder] dropped, found by the index of the encoders; how many. One writer at a
     * time, as [save]: a name encoded anew at once by the encoder in use is not dropped.
     */
    @Synchronized
    override fun dropOf(encoder: String, portion: Int): Int =
        db.deleteFrom(FACET_VALUE_VECTOR).where(FACET_VALUE_VECTOR.ENCODER.eq(encoder)).limit(portion).execute()

    /**
     * One writer at a time: the chances of two works read at once encode the same new names at once, and H2's MERGE of
     * two of them is no merge — the second insert breaks the primary key.
     */
    @Synchronized
    fun save(facet: String, encoder: String, rows: List<Triple<String, String, FloatArray>>) {
        // One statement prepared and bound a row each, not each row's statement — its vector inlined — parsed apart
        rows.chunked(BATCH).forEach { chunk ->
            val batch =
                db.batch(
                    db.mergeInto(
                            FACET_VALUE_VECTOR,
                            FACET_VALUE_VECTOR.FACET,
                            FACET_VALUE_VECTOR.VALUE_KEY,
                            FACET_VALUE_VECTOR.ENCODER,
                            FACET_VALUE_VECTOR.NAME_HASH,
                            FACET_VALUE_VECTOR.VEC,
                        )
                        .key(FACET_VALUE_VECTOR.FACET, FACET_VALUE_VECTOR.VALUE_KEY)
                        .values(null as String?, null as String?, null as String?, null as String?, null as ByteArray?)
                )
            chunk.forEach { (key, hash, vector) ->
                batch.bind(facet, key.take(KEY_LENGTH), encoder, hash, ByteVectors.pack(vector))
            }
            batch.execute()
        }
    }
}

/** A fitting's report ([FitReport]) as the JSON it is kept as. */
private object FitReports {
    private val JSON = JsonMapper.builder().build()

    fun toJson(r: FitReport): String =
        JSON.writeValueAsString(
            mapOf(
                "chosen" to r.chosen,
                "loss" to r.loss,
                "lossError" to r.lossError,
                "fromScratch" to r.fromScratch,
                "tried" to
                    r.tried.map {
                        mapOf(
                            "settings" to it.settings,
                            "loss" to it.loss,
                            "lossError" to it.lossError,
                            "millis" to it.millis,
                        )
                    },
            )
        )

    /** Null of a text not of this shape: a report is shown, never relied on. */
    fun fromJson(text: String): FitReport? = runCatching {
        val n = JSON.readTree(text)
        fun settings(of: JsonNode) = of.properties().associate { it.key to it.value.asString() }
        FitReport(
            settings(n.get("chosen")),
            n.get("loss").asDouble(),
            n.get("lossError").asDouble(),
            n.get("tried")
                .let { t -> (0 until t.size()).map { t.get(it) } }
                .map {
                    FitTry(
                        settings(it.get("settings")),
                        it.get("loss").asDouble(),
                        it.get("lossError").asDouble(),
                        it.get("millis").asLong(),
                    )
                },
            n.get("fromScratch").asBoolean(),
        )
    }
        .getOrNull()
}
