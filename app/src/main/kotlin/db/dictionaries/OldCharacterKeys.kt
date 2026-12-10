package db.dictionaries

import io.github.vlsergey.recommend4me.plugin.DictionariesBefore
import java.sql.Connection

/**
 * THE CHARACTERS THE VALUES KEPT BEFORE THE CHARACTERS WERE NUMBERS NAMED (2026-12-10), read of the dictionaries by
 * their connection [c]: a value "<catalogue>:<entry>" of a catalogue or a site the dictionaries keep entries of — the
 * original characters' "oc:female" and "oc:male" among them — is the character of that entry; any other, a word the
 * user typed, the character the user named so, any case — of several, the first made.
 */
class OldCharacterKeys(private val c: Connection) : DictionariesBefore {
    /** The sources the dictionaries keep entries of the characters of: "wikidata", "oc". */
    private val sources: Set<String> =
        c.createStatement().use { s ->
            s.executeQuery("SELECT DISTINCT source FROM character_entry").use { r ->
                buildSet { while (r.next()) add(r.getString(1)) }
            }
        }

    /** Whether the [key] is "<source>:<entry>" of a source the dictionaries keep entries of, or of a catalogue. */
    fun ofEntry(key: String): Pair<String, String>? {
        val source = key.substringBefore(':', "")
        return if (source in sources || source == CATALOGUE) source to key.substringAfter(':') else null
    }

    override fun characterOfOldKey(key: String): Long? {
        val entry = ofEntry(key)
        return if (entry != null)
            first("SELECT normalized FROM character_entry WHERE source = ? AND entry = ?", entry.first, entry.second)
        else first("SELECT MIN(id) FROM normalized_character WHERE LOWER(name) = ?", key.trim().lowercase())
    }

    /** The number of the first row of the [sql] of the [values], null of none or of a null. */
    private fun first(sql: String, vararg values: String): Long? =
        c.prepareStatement(sql).use { s ->
            values.forEachIndexed { k, v -> s.setString(k + 1, v) }
            s.executeQuery().use { r -> if (r.next()) r.getLong(1).takeIf { !r.wasNull() } else null }
        }

    private companion object {
        /** The catalogue the characters were read of before: an entry of it kept is one even when none is bound now. */
        const val CATALOGUE = "wikidata"
    }
}
