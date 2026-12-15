package io.github.vlsergey.recommend4me.tagtext

import io.github.vlsergey.recommend4me.encoder.TextPieces
import io.github.vlsergey.recommend4me.matrix.Blas
import io.github.vlsergey.recommend4me.matrix.Floats
import io.github.vlsergey.recommend4me.piece.PieceSpan
import io.github.vlsergey.recommend4me.piece.PieceSpans

/** A tag held against the pieces of a work: its key, the pieces of its names, and the parts it is read in. */
internal class SpanCandidate(val key: String, val names: List<List<FloatArray>>, val parts: Set<String>)

/** A tag's best span of the pieces of a work: the part it is in, and the span of its closest name ([PieceSpans]). */
internal class TagSpan(val key: String, val partId: String, val span: PieceSpan)

/**
 * OF EVERY TAG ITS BEST SPAN OF THE PIECES OF A WORK'S CHAPTERS — the place where its name is said, as the search finds
 * a line's ([PieceSpans]): of every run of windows of a part read by their pieces, those pieces held against every
 * piece of every name of every tag read in the part by one product of the two matrices; of every name its best span, of
 * a tag the best of its names'. A span [allowed] not — answered on for the tag — passed over for the next. The numbers
 * of the pieces are the part's whole text's.
 */
internal class ClosestSpans(private val allowed: (key: String, partId: String, from: Int, to: Int) -> Boolean) {

    /**
     * The best span of every one of the [candidates] in the runs of windows [read] of the parts it is read in, by part;
     * one of none left out.
     */
    fun of(candidates: List<SpanCandidate>, read: Map<String, List<TextPieces>>): Map<String, TagSpan> {
        val best = HashMap<String, TagSpan>()
        read.forEach { (part, runs) ->
            val here = candidates.filter { part in it.parts && it.names.isNotEmpty() }
            if (here.isNotEmpty()) runs.forEach { inRun(part, it, here, best) }
        }
        return best
    }

    /**
     * The [here] tags held against the pieces of the run of windows [run] of the part [part]: each one's best span kept
     * in [best].
     */
    private fun inRun(part: String, run: TextPieces, here: List<SpanCandidate>, best: MutableMap<String, TagSpan>) {
        val n = run.pieces.size
        if (n == 0) return
        val w = run.pieces[0].size
        val pieces = Floats(n * w)
        run.pieces.forEachIndexed { t, v -> for (j in 0 until w) pieces[t * w + j] = v[j] }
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
        // The cosine of every piece of the run with every piece of every name
        val sim = Floats(n * q)
        Blas.gemm(false, true, n, q, w, pieces, 0, w, names, 0, w, sim, 0, q)
        val first = run.first
        var column = 0
        here.forEach { tag ->
            tag.names.forEach { line ->
                val at = column
                val span =
                    PieceSpans.of(n, line.size, { from, to -> allowed(tag.key, part, first + from, first + to) }) { t, i
                        ->
                        sim[t * q + at + i]
                    }
                if (span != null && span.score > (best[tag.key]?.span?.score ?: Double.NEGATIVE_INFINITY))
                    best[tag.key] =
                        TagSpan(
                            tag.key,
                            part,
                            PieceSpan(span.score, first + span.from, first + span.to, span.marked.map { first + it }),
                        )
                column += line.size
            }
        }
    }

    companion object {
        /**
         * The closeness of the pieces [span] to the tag of the pieces of the [names], as its best span is scored: of
         * its closest name, the mean over the name's pieces of the best cosine of a piece of the span; null of no piece
         * or no name.
         */
        fun scoreOf(span: List<FloatArray>, names: List<List<FloatArray>>): Double? =
            if (span.isEmpty()) null
            else
                names
                    .filter { it.isNotEmpty() }
                    .maxOfOrNull { line ->
                        line.sumOf { q -> span.maxOf { p -> q.indices.sumOf { (q[it] * p[it]).toDouble() } } } /
                            line.size
                    }
    }
}
