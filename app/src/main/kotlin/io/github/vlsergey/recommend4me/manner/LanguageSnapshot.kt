package io.github.vlsergey.recommend4me.manner

import io.github.vlsergey.recommend4me.source.TypeStore

/**
 * THE TOPS OF THE LANGUAGES A MODEL READS THE MANNERS BY (owner, 2026-12-01: "bind the snapshot of the top of the
 * language to the model", "not only the model of the grades, but the models of the duplicates' search too"): the shifts
 * of a work's top from its language's ([LanguageShifts]) are of the language's top as it was when the model learnt of
 * them, kept with the model ([packed]) and read by every scoring of it — the tops of the languages made anew since
 * ([LanguageTops.make]) shift nothing the model reads till it learns again.
 */
class LanguageSnapshot(private val tops: Map<String, WordTop>) {

    /** The shifts from the top of the [language], of its first [first] words; none of a language of no top. */
    fun shifts(language: String, first: Int): LanguageShifts? = tops[language]?.let { LanguageShifts(it, first) }

    /** Every language's top as the share of a top's words in it is read ([LanguageShifts.mass]). */
    private val masses = tops.mapValues { LanguageShifts(it.value, 0) }

    /** The shifts from the top of every language, of its first [first] words: of many tops, made once. */
    fun everyShifts(first: Int): Map<String, LanguageShifts> = tops.mapValues { LanguageShifts(it.value, first) }

    /** The language the [top] shares the most of its words with ([LanguageShifts.mass]); none of no such language. */
    fun likeliest(top: WordTop): String? =
        masses.entries
            .map { (language, own) -> language to own.mass(top) }
            .filter { it.second > 0.0 }
            .maxByOrNull { it.second }
            ?.first

    /** The languages of a top, in the order of their names. */
    private val names: List<String> = tops.keys.sorted()

    /**
     * The number of the [language] among those of a top, from one, in the order of their names — of one snapshot, one
     * language's alike wherever it is asked —; nought of a language of none.
     */
    fun number(language: String): Int = names.binarySearch(language).let { if (it >= 0) it + 1 else 0 }

    /** The tops as kept with a model: every one packed ([WordTop.pack]). */
    fun packed(): Map<String, ByteArray> = tops.mapValues { it.value.pack() }

    companion object {
        /** The tops of the languages of the [type] as they are now: what a model learning now reads. */
        fun current(type: TypeStore) = LanguageSnapshot(type.mannerTops.languages.all())

        /** The tops [packed] with a model ([packed]). */
        fun unpack(packed: Map<String, ByteArray>) = LanguageSnapshot(packed.mapValues { WordTop.unpack(it.value) })
    }
}
