package io.github.vlsergey.recommend4me.source.ffn

import java.nio.charset.Charset
import org.jsoup.nodes.Element
import org.jsoup.nodes.TextNode
import org.jsoup.select.NodeTraversor
import org.jsoup.select.NodeVisitor

/**
 * THE TEXTS IN A CYRILLIC ALPHABET THE SITE KEEPS MISREAD (owner, 2026-12-01, of
 * https://www.fanfiction.net/s/976118/1/): the works of the site's early years written in windows-1251 are kept as if
 * their bytes were of windows-1252 — the title "Обратная сторона медали" shown "Îáðàòíàÿ ñòîðîíà Ìåäàëè". Of a work the
 * site says is in a language of windows-1251 ([LANGUAGES]), a text is read back — its characters taken as the bytes of
 * windows-1252, the bytes read as windows-1251 — when it has no Cyrillic letter of its own and, read back, more
 * Cyrillic letters than Latin ones: a text in another alphabet of a work said Russian ("Quando a escuridão é uma visão
 * clara") stays as it is, as does one the site keeps right.
 */
internal object FfnMisread {

    /** The languages written in windows-1251, by their codes: no text of a work of another is read back. */
    val LANGUAGES = setOf("ru", "uk", "be", "bg", "sr", "mk")

    private val WINDOWS_1251 = Charset.forName("windows-1251")

    /**
     * The bytes of windows-1252 by the characters it gives them, of its range where it differs from Latin-1; a byte it
     * leaves unassigned is kept as Latin-1 keeps it, the character of its number.
     */
    private val WINDOWS_1252: Map<Char, Byte> =
        (FIRST_DIFFERENT..LAST_DIFFERENT).associate { b ->
            val c = String(byteArrayOf(b.toByte()), Charset.forName("windows-1252"))[0]
            (if (c == '�') b.toChar() else c) to b.toByte()
        }

    /** The text read back as windows-1251 ([FfnMisread]); null of a text not misread. */
    fun repaired(text: String): String? {
        val read = readBack(text) ?: return null
        val cyrillic = read.count { Character.UnicodeBlock.of(it) == Character.UnicodeBlock.CYRILLIC }
        val latin = read.count { it in 'a'..'z' || it in 'A'..'Z' }
        return read.takeIf { cyrillic > latin }
    }

    /** Every text under [element] read back when its whole text, but the elements [except] selects, is misread. */
    fun repair(element: Element, except: String? = null) {
        val own = if (except == null) element else element.clone().also { it.select(except).remove() }
        if (repaired(own.wholeText()) == null) return
        NodeTraversor.traverse(
            NodeVisitor { node, _ ->
                if (node is TextNode && (except == null || (node.parent() as? Element)?.closest(except) == null))
                    readBack(node.wholeText)?.let { node.text(it) }
            },
            element,
        )
    }

    /** Of a language by its code: whether its texts may be misread ([LANGUAGES]). */
    fun of(languages: Collection<String>): Boolean = languages.any { it in LANGUAGES }

    /**
     * The text's characters as the bytes of windows-1252, read as windows-1251; null of a character it has no byte of.
     */
    private fun readBack(text: String): String? {
        val bytes = ByteArray(text.length)
        text.forEachIndexed { i, c ->
            bytes[i] =
                when {
                    c.code < FIRST_DIFFERENT || c.code in LAST_DIFFERENT + 1..LAST_BYTE -> c.code.toByte()
                    else -> WINDOWS_1252[c] ?: return null
                }
        }
        return String(bytes, WINDOWS_1251)
    }

    /** The range of the bytes where windows-1252 gives other characters than Latin-1. */
    private const val FIRST_DIFFERENT = 0x80
    private const val LAST_DIFFERENT = 0x9F
    private const val LAST_BYTE = 0xFF
}
