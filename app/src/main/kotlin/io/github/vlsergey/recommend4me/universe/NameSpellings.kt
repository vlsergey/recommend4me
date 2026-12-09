package io.github.vlsergey.recommend4me.universe

/**
 * THE OTHER SPELLINGS OF A NAME, A JAPANESE ONE WRITTEN IN RUSSIAN BY EITHER OF ITS SYSTEMS (owner, 2026-12-09): the
 * fan sites name a character as the fans spell Japanese ("Наруто Узумаки", "Орочимару", "Итадори Юджи", "Шизуку"), the
 * catalogue — Wikidata's Russian labels — by Polivanov's system ("Наруто Удзумаки", "Оротимару", "Юдзи Итадори",
 * "Сидзуку"), and a site's word typed into the search of a field found nothing of the character the universe has. A
 * value of the characters and the pairings goes with these spellings of its names, the search finding it by any of them
 * as by its names; never shown. A rule of spelling, not a guess: an ordinary name spelled so as well only finds more —
 * everything found is shown for the user to choose.
 *
 * A name is brought to Polivanov's system first — "дж" and a lone "з" as "дз", "ш" as "с", "ч" as "т", "е" as "э", the
 * vowel after them softened — whatever it was written in, then spelled as the fans do from there, "дзи" either as "джи"
 * ("Юджи") or as "зи" ("Юзи"): a name of either system, or of the fans' either way, has the other spellings.
 */
object NameSpellings {
    /**
     * The spellings of the [names] they are not written in already, lower case: of each its Polivanov's and the fans'
     * two.
     */
    fun of(names: Collection<String>): List<String> {
        val own = names.map { it.lowercase() }
        return own.flatMap { name ->
                val polivanov = spelled(name, POLIVANOV)
                listOf(polivanov, spelled(polivanov, FANS_JOINED), spelled(polivanov, FANS))
            }
            .distinct()
            .filter { it !in own }
    }

    /** The [text] with every piece the [table] has replaced, the longest at a place first, the rest as it is. */
    private fun spelled(text: String, table: Map<String, String>): String {
        val out = StringBuilder(text.length + text.length / 2)
        var i = 0
        while (i < text.length) {
            val piece =
                (LONGEST downTo 1).firstNotNullOfOrNull { n -> text.substringOrNull(i, n)?.takeIf { it in table } }
            if (piece == null) out.append(text[i++])
            else {
                out.append(table.getValue(piece))
                i += piece.length
            }
        }
        return out.toString()
    }

    private fun String.substringOrNull(from: Int, length: Int) =
        if (from + length <= this.length) substring(from, from + length) else null

    /** The longest piece a table replaces. */
    private const val LONGEST = 3

    /**
     * The fans' spelling to Polivanov's: "дж" and a lone "з" as "дз", "ш" as "с", "ч" as "т", the vowel after them
     * softened ("ша" — "ся"), "е" as "э"; "дз" kept as it is.
     */
    private val POLIVANOV =
        mapOf(
            "дз" to "дз",
            "з" to "дз",
            "джи" to "дзи",
            "джа" to "дзя",
            "джу" to "дзю",
            "джо" to "дзё",
            "дже" to "дзэ",
            "дж" to "дз",
            "ши" to "си",
            "ша" to "ся",
            "шу" to "сю",
            "шо" to "сё",
            "ше" to "сэ",
            "ш" to "с",
            "чи" to "ти",
            "ча" to "тя",
            "чу" to "тю",
            "чо" to "тё",
            "че" to "тэ",
            "ч" to "т",
            "е" to "э",
        )

    /** Polivanov's spelling to the fans': "дз" as "з", "си" as "ши", "ти" as "чи", the vowel after them hardened. */
    private val FANS =
        mapOf(
            "дз" to "з",
            "си" to "ши",
            "ся" to "ша",
            "сю" to "шу",
            "сё" to "шо",
            "ти" to "чи",
            "тя" to "ча",
            "тю" to "чу",
            "тё" to "чо",
            "э" to "е",
        )

    /** The fans' spelling of "дз" before "и" and a softened vowel as "дж": "Юджи", "Годжо". */
    private val FANS_JOINED = FANS + mapOf("дзи" to "джи", "дзя" to "джа", "дзю" to "джу", "дзё" to "джо")
}
