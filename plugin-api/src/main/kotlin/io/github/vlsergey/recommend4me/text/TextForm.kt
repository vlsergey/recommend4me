package io.github.vlsergey.recommend4me.text

/**
 * THE FORM A TEXT IS READ IN, AS ITS READER ASKS FOR IT: a repository of texts keeps them as the sites gave them and
 * gives each in the form asked (owner, 2026-12-09: "the standard procedure at the level of the repository cuts; the
 * rest say themselves what they want: the normalized text or the original"). Asked after 20 pairs of one text were told
 * two texts: the sites hyphenate their texts by soft hyphens (fanfics.me, ficbook), and a text cut into words across
 * one gave a word in two.
 */
enum class TextForm {
    /**
     * As the site gave it, every character kept: what is shown or quoted, what is counted as the site counts it, and
     * what an encoder cuts into pieces whose places in the text are kept with them.
     */
    ORIGINAL {
        override fun of(text: String): String = text
    },

    /**
     * The characters nobody sees taken out — Unicode's format characters: a soft hyphen, a space of no width, a joiner,
     * a mark of direction, a byte order mark —, the letters around one a word, as a reader sees it: what is cut into
     * words or compared letter by letter.
     */
    NORMALIZED {
        override fun of(text: String): String = if (text.none(::invisible)) text else text.filterNot(::invisible)
    };

    /** The [text] in this form. */
    abstract fun of(text: String): String

    private companion object {
        fun invisible(c: Char): Boolean = c.category == CharCategory.FORMAT
    }
}
