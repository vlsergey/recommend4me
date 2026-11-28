package io.github.vlsergey.recommend4me.item

/**
 * A VALUE'S NAME AS COMPARED TO ANOTHER'S — "Магия" of one site's tag and "магия " of another's, "Гарри Поттер." and
 * "гарри поттер" of two fandoms — kept with the name of every value of a facet (`facet_value.name_key`) and found by
 * its index: a site's tag or fandom seen first is bound by it to the normalized one of its name, read by the keys alone
 * (owner, 2026-11-28: "replace the punctuation with spaces, trim the spaces at the ends, make double spaces single").
 */
object NameKey {
    private val PUNCTUATION = Regex("""\p{P}+""")
    private val SPACES = Regex("""[\s\p{Z}]+""")

    /** The key of the [name]: in lower case, its punctuation spaces, its spaces single, none at its ends. */
    fun of(name: String): String = name.lowercase().replace(PUNCTUATION, " ").replace(SPACES, " ").trim()
}
