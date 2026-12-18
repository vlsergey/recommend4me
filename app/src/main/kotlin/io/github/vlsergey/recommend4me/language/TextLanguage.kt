package io.github.vlsergey.recommend4me.language

import io.github.vlsergey.recommend4me.contenttype.StandardLanguages
import java.util.Locale
import opennlp.tools.langdetect.LanguageDetectorModel
import opennlp.tools.langdetect.ThreadSafeLanguageDetectorME

/**
 * THE LANGUAGE A WORK'S TEXTS ARE WRITTEN IN, told of them as one (owner, 2026-12-11: "the language of a work is told
 * automatically at once of the whole work: as much text as there is, so much is fed to the detector") — Apache
 * OpenNLP's detector of 103 languages, of [CHUNK] characters after [CHUNK] of the texts in their order, each piece's
 * chances weighed by its length, till the language is sure ([SURE]: the whole of every work read took 6.5 hours of the
 * 1.5 million works); of fewer than [LONG_WORDS] words, none: a few words of names and tags tell nothing sure.
 */
object TextLanguage {
    /** Who tells a work's language so, as an agent answering is named: the model of the detector. */
    const val TELLER = "opennlp/langdetect-183"

    /** The fewest words a work's language is told by. */
    private const val LONG_WORDS = 50

    /** The characters the detector is given at once: a chapter whole is a megabyte. */
    private const val CHUNK = 10_000

    /** The fewest pieces of [CHUNK] characters a language is sure by, if the texts have them. */
    private const val SURE_AFTER = 3

    /** The share of the pieces read, by their lengths, the likeliest language is the likeliest of when it is sure. */
    private const val SURE = 0.95

    /** The model of the detector, a resource of the application read once for the process: not data. */
    private const val MODEL = "langdetect-183.bin"

    /** The detector: of many threads at once, a detector of its own for each. */
    private val detector: ThreadSafeLanguageDetectorME by lazy {
        val model =
            TextLanguage::class.java.classLoader.getResourceAsStream(MODEL)?.use { LanguageDetectorModel(it) }
                ?: error("No model of the languages: $MODEL")
        ThreadSafeLanguageDetectorME(model)
    }

    /**
     * The detector's codes (ISO 639-3) to the application's (ISO 639-1), as a language tag of today names them: `ind`
     * is `id`, never the `in` of old Java's list (a site's Indonesian, `id`, was told another language so).
     */
    private val BY_THREE: Map<String, String> =
        Locale.getISOLanguages().associate { Locale.of(it).isO3Language to Locale.of(it).language }

    /**
     * The language (ISO 639-1) the [texts] are written in, read as wanted — a chapter read only when the ones before
     * made it sure. A short chapter can still suggest a stemmer ([allowShort]). An answer on a work needs at least
     * [LONG_WORDS] words.
     */
    fun of(texts: Sequence<String>, allowShort: Boolean = false): String? {
        // Each piece's likeliest language, by the piece's length: a vote of every piece, as long as it is
        val votes = HashMap<String, Int>()
        var words = 0
        var read = 0
        for (piece in pieces(texts.filter { it.isNotBlank() })) {
            words += words(piece)
            val likeliest = detector.predictLanguage(piece).lang
            votes.merge(likeliest, piece.length, Int::plus)
            read++
            if (read >= SURE_AFTER && votes.values.max() >= SURE * votes.values.sum()) break
        }
        if (!allowShort && words < LONG_WORDS) return null
        return votes.maxByOrNull { it.value }?.key?.let(BY_THREE::get)?.takeIf { it in StandardLanguages.NAMES }
    }

    /** The [texts] in pieces of [CHUNK] characters at most, in their order, each cut as it is wanted. */
    private fun pieces(texts: Sequence<String>): Sequence<CharSequence> = sequence {
        texts.forEach { text ->
            var from = 0
            while (from < text.length) {
                val to = minOf(text.length, from + CHUNK)
                yield(text.subSequence(from, to))
                from = to
            }
        }
    }

    /** How many words the [piece] has, up to [LONG_WORDS]: no more is wanted. */
    private fun words(piece: CharSequence): Int {
        var n = 0
        var inWord = false
        for (c in piece) {
            val letter = Character.isLetterOrDigit(c)
            if (letter && !inWord && ++n >= LONG_WORDS) return n
            inWord = letter
        }
        return n
    }
}
