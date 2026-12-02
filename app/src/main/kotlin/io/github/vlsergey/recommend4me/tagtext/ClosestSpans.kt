package io.github.vlsergey.recommend4me.tagtext

import io.github.vlsergey.recommend4me.matrix.Blas
import io.github.vlsergey.recommend4me.matrix.Floats
import io.github.vlsergey.recommend4me.piece.PieceCodebook
import io.github.vlsergey.recommend4me.piece.PieceSpan
import io.github.vlsergey.recommend4me.piece.PieceSpans

/** A tag held against the pieces of a work: its key, the pieces of its names, and the parts it is read in. */
internal class SpanCandidate(val key: String, val names: List<List<FloatArray>>, val parts: Set<String>)

/** A tag's best span of the pieces of a work: the part it is in, and the span of its closest name ([PieceSpans]). */
internal class TagSpan(val key: String, val partId: String, val span: PieceSpan)

/**
 * OF EVERY TAG ITS BEST SPAN OF THE PIECES OF A WORK'S CHAPTERS — the place where its name is said, as the search finds
 * a line's ([PieceSpans]): of every part, its pieces read of their codes once, held against every piece of every name
 * of every tag read in it by one product of the two matrices; of every name its best span, of a tag the best of its
 * names' in every part. A span [allowed] not — answered on for the tag — passed over for the next.
 */
internal class ClosestSpans(
    private val codebook: PieceCodebook,
    private val allowed: (key: String, partId: String, from: Int, to: Int) -> Boolean,
) {

    /**
     * The best span of every one of the [candidates] in the parts of the [codes] it is read in; one of none left out.
     */
    fun of(candidates: List<SpanCandidate>, codes: Map<String, ByteArray>): Map<String, TagSpan> {
        val best = HashMap<String, TagSpan>()
        codes.forEach { (part, own) ->
            val here = candidates.filter { part in it.parts && it.names.isNotEmpty() }
            if (here.isNotEmpty()) inPart(part, own, here, best)
        }
        return best
    }

    /**
     * The [here] tags held against the pieces of the part [part] of the [codes]: each one's best span kept in [best].
     */
    private fun inPart(part: String, codes: ByteArray, here: List<SpanCandidate>, best: MutableMap<String, TagSpan>) {
        val w = codebook.width
        val n = codes.size / codebook.bytes
        if (n == 0) return
        val pieces = Floats(n * w)
        val v = FloatArray(w)
        for (t in 0 until n) {
            codebook.decode(codes, t * codebook.bytes, v)
            for (j in 0 until w) pieces[t * w + j] = v[j]
        }
        val lines = here.flatMap { it.names }
        val q = lines.sumOf { it.size }
        val names = Floats(q * w)
        var row = 0
        lines.forEach { line ->
            line.forEach { p ->
                for (j in 0 until w) names[row * w + j] = p[j]
                row++
            }
        }
        // The cosine of every piece of the part with every piece of every name
        val sim = Floats(n * q)
        Blas.gemm(false, true, n, q, w, pieces, 0, w, names, 0, w, sim, 0, q)
        var column = 0
        here.forEach { tag ->
            tag.names.forEach { line ->
                val first = column
                val span =
                    PieceSpans.of(n, line.size, { from, to -> allowed(tag.key, part, from, to) }) { t, i ->
                        sim[t * q + first + i]
                    }
                if (span != null && span.score > (best[tag.key]?.span?.score ?: Double.NEGATIVE_INFINITY))
                    best[tag.key] = TagSpan(tag.key, part, span)
                column += line.size
            }
        }
    }

    companion object {
        /**
         * The closeness of the pieces [from] until [to] of the [codes] to the tag of the pieces of the [names], as its
         * best span is scored: of its closest name, the mean over the name's pieces of the best cosine of a piece of
         * the span; null of a span the codes have not.
         */
        fun scoreOf(
            codebook: PieceCodebook,
            codes: ByteArray,
            from: Int,
            to: Int,
            names: List<List<FloatArray>>,
        ): Double? {
            if (from < 0 || to > codes.size / codebook.bytes || from >= to) return null
            val span = (from until to).map { codebook.decode(codes, it * codebook.bytes) }
            return names
                .filter { it.isNotEmpty() }
                .maxOfOrNull { line ->
                    line.sumOf { q -> span.maxOf { p -> q.indices.sumOf { (q[it] * p[it]).toDouble() } } } / line.size
                }
        }
    }
}
