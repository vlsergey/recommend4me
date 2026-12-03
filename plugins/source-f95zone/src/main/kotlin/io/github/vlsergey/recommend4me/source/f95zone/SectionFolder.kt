package io.github.vlsergey.recommend4me.source.f95zone

import io.github.vlsergey.recommend4me.source.f95zone.PostToken.Emphasis
import io.github.vlsergey.recommend4me.source.f95zone.PostToken.Label
import io.github.vlsergey.recommend4me.source.f95zone.PostToken.Spoiler
import io.github.vlsergey.recommend4me.source.f95zone.PostToken.Text

/** What the first post of a thread says, by its sections. */
internal class FirstPost(
    val overview: String?,
    val overviewSpoilers: String?,
    val genre: String?,
    val changelog: String?,
    val changelogLatest: String?,
    val developerNotes: String?,
    val attributes: Map<String, String>,
    val spoilersHidden: Boolean,
)

/**
 * Folds the tokens of a first post ([PostTokens]) into its sections: a label of the template ("Overview", "Genre",
 * "Changelog" …) opens its section, any other label an attribute ("OS: Windows") whose value is the text up to the next
 * label. One folder folds one post.
 */
internal class SectionFolder {

    private enum class Section {
        PREAMBLE,
        OVERVIEW,
        GENRE,
        CHANGELOG,
        DEVELOPER_NOTES,
        OTHER,
        IGNORED,
    }

    private val texts = mutableMapOf<Section, StringBuilder>()
    private val changelogTokens = mutableListOf<PostToken>()
    private val overviewSpoilers = StringBuilder()
    private val attributes = linkedMapOf<String, String>()
    private var spoilersHidden = false

    private var section = Section.PREAMBLE
    private var otherLabel: String? = null
    private var otherText = StringBuilder()

    fun fold(tokens: List<PostToken>): FirstPost {
        for (token in tokens) {
            when (token) {
                is Label -> label(token)
                is Spoiler -> spoiler(token)
                is Text -> text(token.text, token)
                is Emphasis -> text(token.text, token)
            }
        }
        closeOther()

        // Threads without an "Overview" label start with the description right away
        val overview = tidied(texts[Section.OVERVIEW]?.toString()) ?: tidied(texts[Section.PREAMBLE]?.toString())
        return FirstPost(
            overview = overview,
            overviewSpoilers = tidied(overviewSpoilers.toString()),
            genre = tidied(texts[Section.GENRE]?.toString()),
            changelog = tidied(texts[Section.CHANGELOG]?.toString()),
            changelogLatest = LatestChangelog.of(changelogTokens),
            developerNotes = tidied(texts[Section.DEVELOPER_NOTES]?.toString()),
            attributes = attributes,
            spoilersHidden = spoilersHidden,
        )
    }

    private fun label(token: Label) {
        val key = token.label.lowercase()
        val target = sectionOf(key)
        when {
            target != null -> {
                closeOther()
                section = target
            }

            // The download block lists platforms as labels ("Win/Linux:", "Mac:"): links, not attributes
            section == Section.IGNORED -> Unit

            // Free-form bold sub-headings inside the overview belong to it
            section == Section.OVERVIEW && key !in KNOWN_ATTRIBUTE_LABELS ->
                textOf(section).append('\n').append(token.label).append(": ")

            else -> {
                closeOther()
                section = Section.OTHER
                otherLabel = token.label
            }
        }
    }

    private fun spoiler(token: Spoiler) {
        spoilersHidden = spoilersHidden || token.hidden
        val text = PostTokens.render(token.tokens)
        when (section) {
            Section.OVERVIEW,
            Section.PREAMBLE -> overviewSpoilers.append('\n').append(text)
            Section.GENRE,
            Section.DEVELOPER_NOTES -> textOf(section).append('\n').append(text)

            Section.CHANGELOG -> {
                textOf(section).append('\n').append(text)
                changelogTokens += token
            }

            Section.OTHER,
            Section.IGNORED -> Unit
        }
    }

    /** The [text] of a [token] of text or emphasis, to the section open. */
    private fun text(text: String, token: PostToken) {
        when (section) {
            Section.OTHER -> otherText.append(text)
            Section.IGNORED -> Unit
            else -> {
                textOf(section).append(text)
                if (section == Section.CHANGELOG) changelogTokens += token
            }
        }
    }

    private fun textOf(section: Section): StringBuilder = texts.getOrPut(section) { StringBuilder() }

    /** Ends the attribute open: its value is kept when short enough, and only the first of a label. */
    private fun closeOther() {
        val label = otherLabel ?: return
        val value = tidied(otherText.toString())
        if (value != null && value.length <= MAX_ATTRIBUTE_LENGTH && label !in attributes) attributes[label] = value
        otherLabel = null
        otherText = StringBuilder()
    }

    private companion object {
        const val MAX_ATTRIBUTE_LENGTH = 200

        val SECTION_BY_LABEL: Map<String, Section> = buildMap {
            listOf("overview", "about", "story", "synopsis", "description", "plot").forEach {
                put(it, Section.OVERVIEW)
            }
            listOf("genre", "genres").forEach { put(it, Section.GENRE) }
            listOf("changelog", "changelogs", "change log", "change-log", "changes", "update notes", "patch notes")
                .forEach { put(it, Section.CHANGELOG) }
            listOf(
                    "developer notes",
                    "developer note",
                    "developer's notes",
                    "developers notes",
                    "dev notes",
                    "dev note",
                    "note from developer",
                    "notes from developer",
                    "translator notes",
                    "translator's notes",
                )
                .forEach { put(it, Section.DEVELOPER_NOTES) }
            listOf("installation", "download", "downloads", "extras", "extra", "mods", "cheats", "cheat").forEach {
                put(it, Section.IGNORED)
            }
        }

        fun sectionOf(key: String): Section? =
            SECTION_BY_LABEL[key]
                ?: when {
                    key.startsWith("download") || key.startsWith("cheat") -> Section.IGNORED
                    key.startsWith("changelog") -> Section.CHANGELOG
                    key.startsWith("developer note") || key.startsWith("dev note") -> Section.DEVELOPER_NOTES
                    else -> null
                }

        /** Labels of the template that end the overview even though they carry no text for the model. */
        private val KNOWN_ATTRIBUTE_LABELS =
            setOf(
                "thread updated",
                "thread update",
                "release date",
                "original name",
                "developer",
                "developers",
                "publisher",
                "translator",
                "translators",
                "censored",
                "censorship",
                "version",
                "os",
                "platform",
                "platforms",
                "language",
                "languages",
                "voiced",
                "length",
                "store",
                "other games",
                "game length",
                "engine",
                "status",
                "artist",
                "writer",
                "price",
            )
    }
}

/**
 * A text of the post tidied: no-break and zero-width spaces made plain, runs of spaces one, lines trimmed, no more than
 * one empty line in a row, a leading colon dropped; null when nothing is left.
 */
internal fun tidied(text: String?): String? {
    if (text == null) return null
    val cleaned =
        text
            .replace('​', ' ')
            .replace(' ', ' ')
            .lines()
            .map { it.replace(Regex("[ \\t]+"), " ").trim() }
            .joinToString("\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
            .removePrefix(":")
            .trim()
    return cleaned.ifEmpty { null }
}
