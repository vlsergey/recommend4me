package io.github.vlsergey.recommend4me.piece

/**
 * The best span of a text for a line searched for: of every span of [SPAN] times the line's pieces, the mean over the
 * line's pieces of the best cosine of a piece of the span (MaxSim, as ColBERT reads a passage) — a meaning is said in a
 * place of a text, and the best of every piece of a chapter of thousands is no place (owner, 2026-11-25: as good of 4,
 * 8 and 16 times the line). [from] until [to] the text's pieces, [marked] the piece every piece of the line matched
 * best.
 */
class PieceSpan(val score: Double, val from: Int, val to: Int, val marked: List<Int>)

object PieceSpans {
    /** The length of a span, in the line's pieces. */
    const val SPAN = 8

    /** The best span of the text of [codes] for the line's pieces [line], read by the [codebook]; null of no piece. */
    fun best(line: List<FloatArray>, codes: ByteArray, codebook: PieceCodebook): PieceSpan? {
        val n = codes.size / codebook.bytes
        val m = line.size
        // The cosine of every piece of the text with every piece of the line
        val sim = Array(n) { FloatArray(m) }
        val v = FloatArray(codebook.width)
        for (t in 0 until n) {
            codebook.decode(codes, t * codebook.bytes, v)
            for (i in 0 until m) {
                var s = 0f
                val q = line[i]
                for (j in v.indices) s += q[j] * v[j]
                sim[t][i] = s
            }
        }
        return of(n, m) { t, i -> sim[t][i] }
    }

    /**
     * The best span of a text of [n] pieces for a line of [m], of the cosine [sim] of the text's piece `t` and the
     * line's piece `i` — the best of those [allowed], of a span's first piece and the one past its last; null of no
     * piece, or of none allowed.
     */
    fun of(
        n: Int,
        m: Int,
        allowed: (from: Int, to: Int) -> Boolean = { _, _ -> true },
        sim: (t: Int, i: Int) -> Float,
    ): PieceSpan? {
        if (n == 0 || m == 0) return null
        val len = minOf(SPAN * m, n)
        val starts = n - len + 1
        val sum = DoubleArray(starts)
        val window = IntArray(n)
        // Of every piece of the line, the maximum of every span by a sliding maximum
        for (i in 0 until m) {
            var head = 0
            var tail = 0
            for (t in 0 until n) {
                while (tail > head && sim(window[tail - 1], i) <= sim(t, i)) tail--
                window[tail++] = t
                if (window[head] <= t - len) head++
                val start = t - len + 1
                if (start >= 0) sum[start] += sim(window[head], i).toDouble()
            }
        }
        return chosen(sum, len, allowed)?.let { c ->
            val marked = (0 until m).map { i -> (c until c + len).maxBy { sim(it, i) } }.distinct().sorted()
            PieceSpan(sum[c] / m, c, c + len, marked)
        }
    }

    /**
     * The first piece of the best span of the [sum]s of every start, spans of [len], of those [allowed] — the best
     * passed over when it is not, the next best by its sum —; null of none allowed. Of the spans of the same best sum
     * in a row — every span holding the same best pieces —, the middle one: what matched stands amid its span, not at
     * its edge.
     */
    private fun chosen(sum: DoubleArray, len: Int, allowed: (from: Int, to: Int) -> Boolean): Int? {
        var best = 0
        for (s in 1 until sum.size) if (sum[s] > sum[best]) best = s
        val first =
            if (allowed(best, best + len)) best
            else sum.indices.sortedByDescending { sum[it] }.firstOrNull { allowed(it, it + len) }
        return first?.let { f ->
            var last = f
            while (last + 1 < sum.size && sum[last + 1] == sum[f] && allowed(last + 1, last + 1 + len)) last++
            (f + last) / 2
        }
    }
}
