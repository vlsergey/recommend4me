package io.github.vlsergey.recommend4me.author

/**
 * A NAME IN LATIN LETTERS: every Cyrillic letter of it written as the Russian and the Ukrainian passports' rule writes
 * it (ГОСТ Р 52535.1-2006 nearly), every other kept — so that "Елена" of one site and "Elena" of another compare letter
 * by letter. Lower case: the names are compared so.
 */
internal object Latin {
    private val LETTERS =
        mapOf(
            'а' to "a",
            'б' to "b",
            'в' to "v",
            'г' to "g",
            'ґ' to "g",
            'д' to "d",
            'е' to "e",
            'ё' to "e",
            'є' to "ie",
            'ж' to "zh",
            'з' to "z",
            'и' to "i",
            'і' to "i",
            'ї' to "i",
            'й' to "i",
            'к' to "k",
            'л' to "l",
            'м' to "m",
            'н' to "n",
            'о' to "o",
            'п' to "p",
            'р' to "r",
            'с' to "s",
            'т' to "t",
            'у' to "u",
            'ф' to "f",
            'х' to "kh",
            'ц' to "ts",
            'ч' to "ch",
            'ш' to "sh",
            'щ' to "shch",
            'ъ' to "",
            'ы' to "y",
            'ь' to "",
            'э' to "e",
            'ю' to "iu",
            'я' to "ia",
        )

    /** The [name] in lower case, its Cyrillic letters in Latin ones. */
    fun of(name: String): String =
        buildString(name.length) { name.lowercase().forEach { c -> append(LETTERS[c] ?: c.toString()) } }
}
