package io.github.vlsergey.recommend4me.source.ffn

import java.nio.charset.Charset
import org.jsoup.nodes.Element
import org.jsoup.nodes.TextNode
import org.jsoup.select.NodeTraversor
import org.jsoup.select.NodeVisitor

/**
 * THE TEXTS IN A CYRILLIC ALPHABET THE SITE KEEPS MISREAD (owner, 2026-12-01, of
 * https://www.fanfiction.net/s/976118/1/): the works of the site's early years written in windows-1251 are kept as if
 * their bytes were of windows-1252 — the title "Обратная сторона медали" shown "Îáðàòíàÿ ñòîðîíà Ìåäàëè". The Cyrillic
 * alphabet so misread is a set of characters of its own ([MISREAD]: "À"–"ÿ", "¨", "¸" and the rest). A work's texts are
 * read back in two steps (owner, 2026-12-03):
 * 1. whether the work is in a Cyrillic alphabet: the site says its language is of windows-1251 ([LANGUAGES]), and its
 *    texts together — on a card its title and summary, on its page its chapters' names and text too — have more
 *    Cyrillic and misread letters than other ones ([cyrillic]): a work in Portuguese the site says is Russian ("Quando
 *    a escuridão é uma visão clara") has none of the first;
 * 2. which of its texts are misread: each with more misread letters than Cyrillic ones (owner: "the wrong characters >
 *    the right ones (Cyrillic)"), the Latin ones not counted — "Ñûùèê Complete now!" is "Сыщик Complete now!", "ÅND" is
 *    "ЕND"; a text of the Cyrillic alphabet with a word of another, "Von Märchen или По мотивам Сказок", is not.
 *
 * A text read back has every misread character the letter it stands for, every other character as it is.
 */
internal object FfnMisread {

    /** The languages written in windows-1251, by their codes: no text of a work of another is read back. */
    val LANGUAGES = setOf("ru", "uk", "be", "bg", "sr", "mk")

    private val WINDOWS_1251 = Charset.forName("windows-1251")
    private val WINDOWS_1252 = Charset.forName("windows-1252")

    /**
     * The characters windows-1252 makes of the bytes of the letters of windows-1251 — and of "№" — each to what it
     * stands for; a byte windows-1252 leaves unassigned is the character of its number, as the browsers read it.
     */
    private val MISREAD: Map<Char, Char> =
        (FIRST_BYTE..LAST_BYTE)
            .mapNotNull { b ->
                val meant = String(byteArrayOf(b.toByte()), WINDOWS_1251)[0]
                val shown = String(byteArrayOf(b.toByte()), WINDOWS_1252)[0].takeIf { it != '�' } ?: b.toChar()
                (shown to meant).takeIf { meant.isLetter() || meant == '№' }
            }
            .toMap()

    /**
     * Whether the texts of one work, together, are in a Cyrillic alphabet: more of their letters Cyrillic or misread
     * than other ones.
     */
    fun cyrillic(texts: Collection<String>): Boolean {
        val letters = texts.flatMap { it.asIterable() }.filter { it.isLetter() }
        val ours = letters.count { isMisread(it) || isCyrillic(it) }
        return ours > letters.size - ours
    }

    /** A text of a work in a Cyrillic alphabet ([cyrillic]) read back; null of a text not misread. */
    fun repaired(text: String): String? = if (misread(text)) readBack(text) else null

    /**
     * The texts of one work under the [elements] read back, but those the elements [except] selects: of a work in a
     * Cyrillic alphabet ([cyrillic]), every element whose text is misread.
     */
    fun repair(elements: List<Element>, except: String? = null) {
        val own = elements.associateWith { e ->
            if (except == null) e else e.clone().also { it.select(except).remove() }
        }
        if (!cyrillic(own.values.map { it.wholeText() })) return
        own.filter { (_, text) -> misread(text.wholeText()) }
            .keys
            .forEach { element ->
                NodeTraversor.traverse(
                    NodeVisitor { node, _ ->
                        if (
                            node is TextNode && (except == null || (node.parent() as? Element)?.closest(except) == null)
                        )
                            node.text(readBack(node.wholeText))
                    },
                    element,
                )
            }
    }

    /** Of a language by its code: whether its texts may be misread ([LANGUAGES]). */
    fun of(languages: Collection<String>): Boolean = languages.any { it in LANGUAGES }

    /** Whether the text has more letters of the misread alphabet than Cyrillic ones. */
    private fun misread(text: String): Boolean = text.count(::isMisread) > text.count(::isCyrillic)

    private fun isMisread(c: Char) = MISREAD[c]?.isLetter() == true

    private fun isCyrillic(c: Char) = c.isLetter() && Character.UnicodeBlock.of(c) == Character.UnicodeBlock.CYRILLIC

    /** Every character of the misread alphabet the letter it stands for, every other as it is. */
    private fun readBack(text: String): String = text.map { MISREAD[it] ?: it }.joinToString("")

    /** The bytes of windows-1251 beyond ASCII. */
    private const val FIRST_BYTE = 0x80
    private const val LAST_BYTE = 0xFF
}
