package io.github.vlsergey.recommend4me.textvector

/**
 * A table of vectors of one source, each of the encoder that made it, found by the index of the encoders: what the
 * vectors of an encoder no longer in use are found and dropped by ([OtherEncoderVectors]).
 */
interface VectorsByEncoder {
    /** An encoder other than [encoder] some vector is kept by: none when every vector is of it. */
    fun otherEncoder(encoder: String): String?

    /** How many vectors are kept by the [encoder]. */
    fun countOf(encoder: String): Int

    /** At most [portion] vectors of the [encoder] dropped; how many. */
    fun dropOf(encoder: String, portion: Int): Int
}
