package io.github.vlsergey.recommend4me.source.f95zone

import io.github.vlsergey.recommend4me.source.f95zone.PostToken.Emphasis
import io.github.vlsergey.recommend4me.source.f95zone.PostToken.Label
import io.github.vlsergey.recommend4me.source.f95zone.PostToken.Spoiler
import io.github.vlsergey.recommend4me.source.f95zone.PostToken.Text

/**
 * The newest entry of a changelog. Changelogs list versions newest first, each under a bold heading with the version
 * (sometimes with its notes in a nested spoiler). The newest entry runs from the first such heading to the next one.
 */
internal object LatestChangelog {

    private const val MAX_CHANGELOG_LATEST_LENGTH = 6000

    /** The longest text taken for a version heading; a longer one is a sentence that names a version. */
    private const val MAX_HEADING_LENGTH = 80

    private val VERSION_HEADING =
        listOf(
            Regex("(?i)^\\s*(v|ver|version)\\s*\\.?\\s*\\d"),
            Regex(
                "(?i)^\\s*(chapter|ch|episode|ep|season|part|act|book|day|week|update|build|release|patch|beta|alpha)" +
                    "\\b\\.?\\s*[\\p{L}\\p{N}]"
            ),
            Regex("^\\s*\\d+(\\.\\d+)+"),
            Regex("(?i)\\bv?\\d+\\.\\d+"),
        )

    /** The newest entry of the changelog whose tokens are [tokens]; null of an empty one. */
    fun of(tokens: List<PostToken>): String? {
        val flat = flatten(tokens)
        val headings =
            flat.indices.filter { i ->
                val t = flat[i]
                (t is Emphasis && isVersionHeading(t.text)) || (t is Label && isVersionHeading(t.label))
            }
        val entry =
            when {
                headings.isEmpty() -> flat
                headings.size == 1 -> flat.subList(headings[0], flat.size)
                else -> flat.subList(headings[0], headings[1])
            }
        return tidied(PostTokens.render(entry))?.take(MAX_CHANGELOG_LATEST_LENGTH)
    }

    private fun isVersionHeading(text: String): Boolean {
        val t = text.trim()
        return t.isNotEmpty() && t.length <= MAX_HEADING_LENGTH && VERSION_HEADING.any { it.containsMatchIn(t) }
    }

    private fun flatten(tokens: List<PostToken>): List<PostToken> = tokens.flatMap {
        if (it is Spoiler) listOf(Text("\n")) + flatten(it.tokens) + Text("\n") else listOf(it)
    }
}
