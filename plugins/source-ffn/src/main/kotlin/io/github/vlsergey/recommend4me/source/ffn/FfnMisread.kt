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
 * alphabet so misread is a set of characters of its own ([MISREAD]: "À"–"ÿ", "¨", "¸" and the rest); a text of a work
 * the site says is in a language of windows-1251 ([LANGUAGES]) that has more of them than other letters is read back,
 * every one of them the letter it stands for, every other character as it is (owner: "take the Russian alphabet, encode
 * it wrong and count how many wrong characters the text has", "more than the other letters"). A text in another
 * alphabet of a work said Russian ("Quando a escuridão é uma visão clara") stays as it is, as does one the site keeps
 * right.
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

    /** The text read back ([FfnMisread]); null of a text not misread. */
    fun repaired(text: String): String? = if (misread(text)) readBack(text) else null

    /** Every text under [element] read back when its whole text, but the elements [except] selects, is misread. */
    fun repair(element: Element, except: String? = null) {
        val own = if (except == null) element else element.clone().also { it.select(except).remove() }
        if (!misread(own.wholeText())) return
        NodeTraversor.traverse(
            NodeVisitor { node, _ ->
                if (node is TextNode && (except == null || (node.parent() as? Element)?.closest(except) == null))
                    node.text(readBack(node.wholeText))
            },
            element,
        )
    }

    /** Of a language by its code: whether its texts may be misread ([LANGUAGES]). */
    fun of(languages: Collection<String>): Boolean = languages.any { it in LANGUAGES }

    /** Whether the text has more letters of the misread alphabet than other letters. */
    private fun misread(text: String): Boolean {
        val wrong = text.count { MISREAD[it]?.isLetter() == true }
        return wrong > text.count { it.isLetter() && MISREAD[it]?.isLetter() != true }
    }

    /** Every character of the misread alphabet the letter it stands for, every other as it is. */
    private fun readBack(text: String): String = text.map { MISREAD[it] ?: it }.joinToString("")

    /** The bytes of windows-1251 beyond ASCII. */
    private const val FIRST_BYTE = 0x80
    private const val LAST_BYTE = 0xFF
}
