package io.github.vlsergey.recommend4me.scenario.item

/**
 * The levels of interest as a scenario names them — "not interesting", "neutral", "interesting" — and the application's
 * numbers of them: a convention of writing scenarios.
 */
object InterestWords {
    private val LEVELS = mapOf("not interesting" to 1, "neutral" to 2, "interesting" to 3)

    /** The application's number of the level a scenario names. */
    fun levelOf(word: String): Int = LEVELS[word] ?: error("no level of interest \"$word\"")

    /** The word of the [level], of none [none]. */
    fun wordOf(level: Int?, none: String): String =
        level?.let { l -> LEVELS.entries.first { it.value == l }.key } ?: none
}
