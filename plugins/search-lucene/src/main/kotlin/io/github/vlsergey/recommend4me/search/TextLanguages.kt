package io.github.vlsergey.recommend4me.search

import io.github.vlsergey.recommend4me.contenttype.StandardLanguages
import java.util.Locale
import opennlp.tools.langdetect.LanguageDetectorModel
import opennlp.tools.langdetect.ThreadSafeLanguageDetectorME

/**
 * THE LANGUAGE A WORK'S TEXTS ARE STEMMED AS ([Stemmers]): told of the whole of them at once as a work's is written
 * (owner, 2026-12-11: "the language of a work is told automatically at once of the whole work: as much text as there
 * is, so much is fed to the detector") — Apache OpenNLP's detector of 103 languages, of every [CHUNK] characters of
 * every text and chapter, each's chances weighed by its length — and told the application, which answers on the work's
 * language where it says another ([IndexWriting.told]); a work of fewer than [LONG_WORDS] words tells nothing sure, nor
 * one of a language no stemmer is known of: its texts stemmed as its field or its description says it is written
 * ([io.github.vlsergey.recommend4me.contenttype.StandardLanguages.DESCRIPTION]).
 */
object TextLanguages {
    /** Who tells a work's language so: the plugin and the model of its detector, as an agent is named. */
    const val TELLER = "lucene/opennlp-langdetect-183"

    /** The fewest words a work tells its own language by: shorter, a few words of names and tags tell nothing sure. */
    const val LONG_WORDS = 50

    /** The characters the detector is given at once: a chapter whole is a megabyte. */
    private const val CHUNK = 10_000

    /**
     * The detector, its model read once for the process: the model is the plugin's, not data. Of many threads at once —
     * the documents written side by side ([LuceneIndex.update]) —: a detector of its own for each thread.
     */
    private val detector: ThreadSafeLanguageDetectorME by lazy {
        val model =
            TextLanguages::class.java.classLoader.getResourceAsStream(MODEL)?.use { LanguageDetectorModel(it) }
                ?: error("No model of the languages: $MODEL")
        ThreadSafeLanguageDetectorME(model)
    }

    /** The detector's codes (ISO 639-3) to the stemmers' (ISO 639-1). */
    private val BY_THREE: Map<String, String> = Locale.getISOLanguages().associateBy { Locale.of(it).isO3Language }

    /**
     * The language (ISO 639-1) the texts of the work of [doc] are written in — its texts and its chapters, not its
     * title nor the names of its values —, told of the whole of them; none of a work too short to tell, nor of a
     * language the application names not.
     */
    fun ofWork(doc: SearchDocument): String? {
        val texts = doc.fields.filter { !it.list && !it.naming }.flatMap { it.values }.filter { it.isNotBlank() }
        if (words(texts) < LONG_WORDS) return null
        val weights = HashMap<String, Double>()
        texts.forEach { text ->
            var from = 0
            while (from < text.length) {
                val to = minOf(text.length, from + CHUNK)
                val length = (to - from).toDouble()
                detector.predictLanguages(text.subSequence(from, to)).forEach {
                    weights.merge(it.lang, it.confidence * length, Double::plus)
                }
                from = to
            }
        }
        return weights.maxByOrNull { it.value }?.key?.let(BY_THREE::get)?.takeIf { it in StandardLanguages.NAMES }
    }

    /**
     * The language the texts of the [field] of the [doc] are stemmed as, of a work whose texts were [told] written in
     * one ([ofWork]) — none when not told: as the field or the work's description says.
     */
    fun of(field: SearchField, doc: SearchDocument, told: String?): String =
        told?.takeIf { it in Stemmers.languages }?.let(Stemmers::of) ?: of(field, doc)

    /**
     * The language the texts of the [field] of the [doc] are stemmed as, by what is written of them: the one its field
     * says it is written in ([SearchField.language]: the site's, the user's or an agent's word) when a stemmer is known
     * of it; else the one its description is written in.
     */
    fun of(field: SearchField, doc: SearchDocument): String =
        field.language?.takeIf { Stemmers.of(it) != Stemmers.DEFAULT || it == Stemmers.DEFAULT }?.let(Stemmers::of)
            ?: Stemmers.of(doc.language)

    /** How many words the [texts] have, up to [LONG_WORDS]: no more is wanted. */
    private fun words(texts: List<String>): Int {
        var n = 0
        for (text in texts) {
            var inWord = false
            for (c in text) {
                val letter = Character.isLetterOrDigit(c)
                if (letter && !inWord && ++n >= LONG_WORDS) return n
                inWord = letter
            }
        }
        return n
    }

    private const val MODEL = "langdetect-183.bin"
}
