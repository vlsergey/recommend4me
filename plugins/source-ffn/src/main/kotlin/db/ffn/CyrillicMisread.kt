package db.ffn

import java.nio.charset.Charset

/**
 * THE TEXTS IN A CYRILLIC ALPHABET THE SITE KEPT MISREAD, as the migrations read them back ([V3__cyrillic_read_back],
 * [V4__cyrillic_read_back_by_cyrillic]): the works of the site's early years written in windows-1251 kept as if their
 * bytes were of windows-1252 — "Обратная сторона медали" kept "Îáðàòíàÿ ñòîðîíà Ìåäàëè". A copy of how the parser read
 * them back as the migrations were written (owner, 2026-12-03: what a migration uses is of the migrations' package, its
 * implementation copied): the parser may change, what a migration did stays.
 *
 * A work is in a Cyrillic alphabet when its language is of windows-1251 ([LANGUAGES]) and its texts together have more
 * Cyrillic and misread letters than other ones ([cyrillic]); of such a work, a text with more misread letters than
 * Cyrillic ones is read back ([repaired]): every misread character the letter it stands for, every other as it is.
 */
internal object CyrillicMisread {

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
