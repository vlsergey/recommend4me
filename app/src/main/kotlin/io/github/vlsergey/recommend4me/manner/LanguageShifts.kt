package io.github.vlsergey.recommend4me.manner

/**
 * THE SHIFTS OF A TOP FROM ITS LANGUAGE'S, what the model reads of a work's, an author's, a series' manner (owner,
 * 2026-12-01: "the numbers of the TOP 100 differences in the order of the top of the language"): of each of the first
 * [first] words of the language's top, the greatest first, the share of the word in the top less its share in the
 * language. A top of several languages — an author writing in two — is read within the language alone:
 * - the words of the top the language's top has — 50 English of an author's thousand, 950 Russian — weigh in it
 *   together what they weigh in the language, their shares those of each among them: the other language's words change
 *   nothing;
 * - a word of the language the top has not, though the language uses it more than the least of the top's words of it —
 *   it could have come into the top, and did not: used less —, takes the language's share less one shift, the same for
 *   every such word, such that the first of them comes to the least of the top's (owner, 2026-12-01: "lower them
 *   linearly, all alike, so that the 51st comes to the 50th English word of the author's");
 * - a word the language uses less than that: no shift, there is no telling.
 */
class LanguageShifts(private val language: WordTop, private val first: Int) {
    /** The first words of the language, the greatest first. */
    private val words: LongArray = language.first(first)

    /** The share the first words have in the language. */
    fun firstShare(): Double = words.sumOf { language.share(it) }

    /** The share in the language of the words of it the [top] has: how much of the top is of the language. */
    fun mass(top: WordTop): Double =
        (0 until language.size).sumOf { k ->
            if (top.count(language.hashes[k]) > 0) language.share(language.hashes[k]) else 0.0
        }

    /**
     * The shifts of the [top] from the language, of each of its first words in their order; noughts of a top of none.
     */
    fun of(top: WordTop): FloatArray {
        val out = FloatArray(first)
        // The words of the language the top has: their mass in the top and in the language
        var inTop = 0L
        var inLanguage = 0.0
        for (k in 0 until language.size) {
            val count = top.count(language.hashes[k])
            if (count > 0) {
                inTop += count
                inLanguage += language.counts[k].toDouble() / language.total
            }
        }
        if (inTop == 0L || language.total == 0L) return out
        fun own(hash: Long) = top.count(hash) * inLanguage / inTop
        fun ofLanguage(hash: Long) = language.share(hash)
        // The least of the top's words of the language, and the shift of those that could have come into it
        var least = Double.MAX_VALUE
        var greatestAbsent = 0.0
        for (k in 0 until language.size) {
            val hash = language.hashes[k]
            if (top.count(hash) > 0) least = minOf(least, own(hash))
            else greatestAbsent = maxOf(greatestAbsent, ofLanguage(hash))
        }
        val shift = (greatestAbsent - least).coerceAtLeast(0.0)
        for (k in words.indices) {
            val hash = words[k]
            val share =
                when {
                    top.count(hash) > 0 -> own(hash)
                    ofLanguage(hash) > least -> (ofLanguage(hash) - shift).coerceAtLeast(0.0)
                    else -> ofLanguage(hash)
                }
            out[k] = (share - ofLanguage(hash)).toFloat()
        }
        return out
    }
}
