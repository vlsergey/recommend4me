package io.github.vlsergey.recommend4me.source.f95zone

import io.github.vlsergey.recommend4me.source.f95zone.PostToken.Emphasis
import io.github.vlsergey.recommend4me.source.f95zone.PostToken.Label
import io.github.vlsergey.recommend4me.source.f95zone.PostToken.Spoiler
import io.github.vlsergey.recommend4me.source.f95zone.PostToken.Text
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

/** A piece of a thread's first post, flattened ([PostTokens]). */
internal sealed interface PostToken {
    data class Text(val text: String) : PostToken

    data class Label(val label: String) : PostToken

    /** Bold text that is not a label; the changelog uses it to mark versions. */
    data class Emphasis(val text: String) : PostToken

    data class Spoiler(private val title: String, val tokens: List<PostToken>, val hidden: Boolean) : PostToken
}

/**
 * Flattens the first post of a thread — free-form BB-code text following a template of bold labels with a colon — into
 * a stream of labels, text and spoilers, which [SectionFolder] then folds into sections.
 */
internal object PostTokens {

    private const val HIDDEN_SPOILER_TEXT = "You don't have permission to view the spoiler content"

    /** The longest bold text taken for an emphasis; a longer one is read as the text it holds. */
    private const val MAX_EMPHASIS_LENGTH = 100

    private val LABEL_PATTERN = Regex("^[\\p{L}][\\p{L}\\p{N} &/'’()+.-]{0,48}$")

    private val DOWNLOAD_HEADING = Regex("(?i)downloads?:?")

    private val BOLD_TAGS = setOf("b", "strong")
    private val SKIPPED_TAGS = setOf("img", "script", "style", "noscript", "iframe", "video", "button")
    private val BLOCK_TAGS = setOf("div", "p", "ul", "ol", "blockquote", "table", "tr", "h1", "h2", "h3", "h4")

    /** The tokens of the post whose body is [root]. */
    fun of(root: Element): List<PostToken> {
        val out = mutableListOf<PostToken>()
        root.childNodes().forEach { tokenize(it, out) }
        return out
    }

    /** The text of [tokens]: a label on a line of its own with its colon, a spoiler's text on lines of its own. */
    fun render(tokens: List<PostToken>): String = buildString {
        tokens.forEach { token ->
            when (token) {
                is Text -> append(token.text)
                is Emphasis -> append(token.text)
                is Label -> append('\n').append(token.label).append(": ")
                is Spoiler -> append('\n').append(render(token.tokens)).append('\n')
            }
        }
    }

    private fun tokenize(node: Node, out: MutableList<PostToken>) {
        when (node) {
            // "DOWNLOAD" on its own, often a big span inside a bold block with other text
            is TextNode ->
                out += if (DOWNLOAD_HEADING.matches(node.wholeText.trim())) Label("Download") else Text(node.wholeText)
            is Element -> tokenizeElement(node, out)
        }
    }

    private fun tokenizeElement(el: Element, out: MutableList<PostToken>) {
        when {
            el.hasClass("bbCodeSpoiler") -> out += spoiler(el)
            el.hasClass("messageHide") || el.hasClass("lbContainer") -> Unit
            el.tagName() in SKIPPED_TAGS -> Unit
            el.tagName() == "br" -> out += Text("\n")
            el.tagName() in BOLD_TAGS -> bold(el, out)
            el.tagName() == "li" -> {
                out += Text("\n- ")
                el.childNodes().forEach { tokenize(it, out) }
                out += Text("\n")
            }

            el.tagName() in BLOCK_TAGS -> {
                out += Text("\n")
                el.childNodes().forEach { tokenize(it, out) }
                out += Text("\n")
            }

            else -> el.childNodes().forEach { tokenize(it, out) }
        }
    }

    private fun spoiler(el: Element): Spoiler {
        val title =
            el.selectFirst(".bbCodeSpoiler-button .button-text")
                ?.text()
                ?.trim()
                ?.removePrefix("Spoiler")
                ?.removePrefix(":")
                ?.trim()
                .orEmpty()
        val content =
            el.selectFirst(".bbCodeSpoiler-content .bbCodeBlock-content") ?: return Spoiler(title, emptyList(), false)
        val hidden = content.ownText().contains(HIDDEN_SPOILER_TEXT)
        return Spoiler(title, if (hidden) emptyList() else of(content), hidden)
    }

    /** A bold element; nested bold elements like <b><b>Text</b></b> are unwrapped first. */
    private fun bold(el: Element, out: MutableList<PostToken>) {
        if (el.children().size == 1 && el.childNodeSize() == 1 && el.child(0).tagName() in BOLD_TAGS)
            bold(el.child(0), out)
        else boldText(el, out)
    }

    /**
     * A bold text is a label when it is short and followed by a colon, either inside the bold ("**Overview:**") or
     * right after it ("**Overview**:").
     */
    private fun boldText(el: Element, out: MutableList<PostToken>) {
        val text = el.wholeText().replace('​', ' ').trim()
        val colonInside = text.endsWith(":")
        val colonAfter = (el.nextSibling() as? TextNode)?.wholeText?.trimStart()?.startsWith(":") == true
        val label = text.removeSuffix(":").trim().replace(Regex("\\s+"), " ")
        when {
            // The download block starts with a big bold "DOWNLOAD" followed by platform names
            text.startsWith("DOWNLOAD") -> out += Label("Download")
            (colonInside || colonAfter) && LABEL_PATTERN.matches(label) -> {
                out += Label(label)
                if (colonAfter) {
                    val next = el.nextSibling() as TextNode
                    next.text(next.wholeText.trimStart().removePrefix(":"))
                }
            }
            isEmphasis(el, text) -> out += Emphasis(text)
            else -> el.childNodes().forEach { tokenize(it, out) }
        }
    }

    /** A short bold text of one line, holding no spoiler: an emphasis, such as a version of the changelog. */
    private fun isEmphasis(el: Element, text: String): Boolean =
        !text.contains('\n') && text.length <= MAX_EMPHASIS_LENGTH && el.select(".bbCodeSpoiler").isEmpty()
}
