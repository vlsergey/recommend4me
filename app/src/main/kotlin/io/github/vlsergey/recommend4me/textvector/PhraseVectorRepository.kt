package io.github.vlsergey.recommend4me.textvector

import io.github.vlsergey.recommend4me.database.AskedKeys
import io.github.vlsergey.recommend4me.database.source.tables.references.PHRASE_VECTOR
import io.github.vlsergey.recommend4me.vector.Vectors
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import org.jooq.DSLContext

/**
 * The vectors of short texts of one source — reviews, phrases — by the key of the text, so a text is encoded once.
 * Written under the lock of the texts' vectors ([writing]): the same phrase met by two encodings at once races as a
 * text's vector does.
 */
class PhraseVectorRepository(private val db: DSLContext, private val writing: ReentrantLock) {

    /**
     * The stored vectors by [encoder] of the texts whose keys are given, by their keys however many: a [BATCH] of them
     * joined to the table as an array ([AskedKeys]), every key a lookup of the index — never the encoder's whole read
     * to pick from (a list of a thousand keys in `IN` read the table through in H2).
     */
    fun phrases(keys: Collection<Long>, encoder: String): Map<Long, FloatArray> =
        halves(keys, encoder).mapValues { Vectors.fromHalf(it.value) }

    /**
     * [phrases] as they are kept: half precision, two bytes a number, little-endian — what a reader that keeps them so
     * ([io.github.vlsergey.recommend4me.matrix.HalfMatrix]) copies as they are.
     */
    fun halves(keys: Collection<Long>, encoder: String): Map<Long, ByteArray> {
        val out = HashMap<Long, ByteArray>()
        keys.distinct().chunked(BATCH).forEach { chunk ->
            val asked = AskedKeys.numbers(chunk)
            db.select(PHRASE_VECTOR.TEXT_KEY, PHRASE_VECTOR.VEC)
                .from(asked.table)
                .join(PHRASE_VECTOR)
                .on(PHRASE_VECTOR.TEXT_KEY.eq(asked.key))
                .where(PHRASE_VECTOR.ENCODER.eq(encoder))
                .fetch { out[it.value1()!!] = it.value2()!! }
        }
        return out
    }

    /**
     * Which of the texts whose keys are given have a vector by [encoder] stored: their keys, the vectors not read — by
     * their keys as [halves] reads them, never every key of the encoder.
     */
    fun kept(keys: Collection<Long>, encoder: String): Set<Long> {
        val out = HashSet<Long>()
        keys.distinct().chunked(BATCH).forEach { chunk ->
            val asked = AskedKeys.numbers(chunk)
            db.select(PHRASE_VECTOR.TEXT_KEY)
                .from(asked.table)
                .join(PHRASE_VECTOR)
                .on(PHRASE_VECTOR.TEXT_KEY.eq(asked.key))
                .where(PHRASE_VECTOR.ENCODER.eq(encoder))
                .fetch { out += it.value1()!! }
        }
        return out
    }

    /** Stores vectors of short texts; one of another encoder under the same key is replaced. */
    fun savePhrases(rows: List<Pair<Long, FloatArray>>, encoder: String) {
        rows.chunked(TextVectorRepository.BATCH).forEach { chunk ->
            // One statement prepared and bound a row each, not each row's statement — its vector inlined — parsed apart
            val merges =
                db.batch(
                    db.mergeInto(PHRASE_VECTOR, PHRASE_VECTOR.TEXT_KEY, PHRASE_VECTOR.ENCODER, PHRASE_VECTOR.VEC)
                        .key(PHRASE_VECTOR.TEXT_KEY)
                        .values(null as Long?, null as String?, null as ByteArray?)
                )
            chunk.forEach { (key, v) -> merges.bind(key, encoder, Vectors.half(v)) }
            // The same phrase met by two encodings at once races as a text's vector does
            writing.withLock { merges.execute() }
        }
    }

    private companion object {
        /** The keys asked for a query at most. */
        const val BATCH = 5000
    }
}
