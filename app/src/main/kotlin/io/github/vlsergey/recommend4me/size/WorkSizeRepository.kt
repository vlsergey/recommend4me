package io.github.vlsergey.recommend4me.size

import io.github.vlsergey.recommend4me.database.model.tables.references.WORK_SIZE_MODEL
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.time.Instant
import org.jooq.DSLContext

/**
 * The model of how many words a site item has to a character, in the model database of its content type: its weight of
 * every feature by the feature's name ([KeptRatios]) and its own numbers ([Variances]), packed in one row — read whole
 * by every reader, written whole by [WordsPerCharLearning] (owner, 2026-11-20: a row a weight, 345 thousand of them,
 * took 5 s to write).
 */
class WorkSizeRepository(private val db: DSLContext) {

    /** The model kept: of none fitted, no weight. */
    fun model(): KeptRatios = KeptRatios(weights())

    /** The weights kept by their names: of none fitted, none. */
    fun weights(): Map<String, Double> =
        db.select(WORK_SIZE_MODEL.CONTENT).from(WORK_SIZE_MODEL).limit(1).fetchOne()?.value1()?.let(::unpack)
            ?: emptyMap()

    /**
     * The [weights] of the model fitted of what was there [now], in place of the last; when examples last came kept
     * with it.
     */
    fun keep(weights: Map<String, Double>, now: Instant) = db.transaction { c ->
        val examples = c.dsl().select(WORK_SIZE_MODEL.EXAMPLES_AT).from(WORK_SIZE_MODEL).limit(1).fetchOne()?.value1()
        c.dsl().deleteFrom(WORK_SIZE_MODEL).execute()
        c.dsl()
            .insertInto(WORK_SIZE_MODEL)
            .set(WORK_SIZE_MODEL.FITTED_AT, now)
            .set(WORK_SIZE_MODEL.EXAMPLES_AT, examples)
            .set(WORK_SIZE_MODEL.CONTENT, pack(weights))
            .execute()
    }

    /** Examples the model learns of came [at]: of a model kept, it waits to be fitted again. */
    fun examplesCame(at: Instant) {
        db.update(WORK_SIZE_MODEL).set(WORK_SIZE_MODEL.EXAMPLES_AT, at).execute()
    }

    /** Whether the model waits to be fitted: none kept, or examples came after it was. */
    fun waits(): Boolean {
        val row =
            db.select(WORK_SIZE_MODEL.FITTED_AT, WORK_SIZE_MODEL.EXAMPLES_AT).from(WORK_SIZE_MODEL).limit(1).fetchOne()
        val examples = row?.value2()
        return row == null || examples != null && examples.isAfter(row.value1())
    }

    private fun pack(weights: Map<String, Double>): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeInt(weights.size)
            weights.forEach { (name, weight) ->
                out.writeUTF(name)
                out.writeDouble(weight)
            }
        }
        return bytes.toByteArray()
    }

    private fun unpack(bytes: ByteArray): Map<String, Double> =
        DataInputStream(ByteArrayInputStream(bytes)).use { input ->
            val n = input.readInt()
            HashMap<String, Double>(n * 2).also { map -> repeat(n) { map[input.readUTF()] = input.readDouble() } }
        }
}
