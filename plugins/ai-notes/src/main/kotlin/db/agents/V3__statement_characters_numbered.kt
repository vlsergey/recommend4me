package db.agents

import io.github.vlsergey.recommend4me.plugin.DictionariesBefore
import io.github.vlsergey.recommend4me.plugin.PluginMigration
import java.sql.Connection
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V3__statement_characters_numbered::class.java)

/**
 * THE CHARACTERS AND THE PAIRINGS THE STATEMENTS WERE FOUND SAYING, BY THE NUMBERS OF THE NORMALIZED CHARACTERS (owner,
 * 2026-12-10: "everything in the API and in the models to the ids of the characters"): a value of the main or the
 * secondary characters kept by its entry of a catalogue ("wikidata:Q42"), its word of an original one ("oc:female") or
 * the name the user typed is the number of its character the dictionaries tell ([DictionariesBefore]); a pairing
 * "pair:<a>|<b>" is "<a>|<b>" of the two numbers, the lesser first. Of a statement found saying two values that are one
 * now, one stays. A value of no character stays as it was, told in the log.
 */
@Suppress("ClassName")
class V3__statement_characters_numbered : PluginMigration {
    override val version = "3"
    override val description = "statement characters numbered"

    override fun migrate(connection: Connection, dictionaries: DictionariesBefore) {
        val rows = ArrayList<Triple<Long, String, String>>()
        connection
            .prepareStatement(
                "SELECT v.statement, v.\"VALUE\", s.facet FROM work_statement_value v " +
                    "JOIN work_statement s ON s.id = v.statement WHERE s.facet IN (?, ?, ?)"
            )
            .use { s ->
                FACETS.forEachIndexed { k, f -> s.setString(k + 1, f) }
                s.executeQuery().use { r ->
                    while (r.next()) rows += Triple(r.getLong("statement"), r.getString("VALUE"), r.getString("facet"))
                }
            }
        var moved = 0
        val lost = HashSet<String>()
        rows.forEach { (statement, value, facet) ->
            val into = numbered(facet, value, dictionaries)
            if (into == null) lost += value
            else if (into != value) {
                move(connection, statement, value, into)
                moved++
            }
        }
        log.info("The statements' values of the characters and the pairings: {} of {} numbered", moved, rows.size)
        if (lost.isNotEmpty()) log.warn("The statements' values of no character left as they were: {}", lost)
    }

    /**
     * The value [value] of the [facet] by the numbers of its characters; itself when it is so already; null of none.
     */
    private fun numbered(facet: String, value: String, dictionaries: DictionariesBefore): String? =
        when {
            facet != PAIRINGS ->
                value.takeIf { it.toLongOrNull()?.toString() == it }
                    ?: dictionaries.characterOfOldKey(value)?.toString()
            !value.startsWith(PAIR) -> value.takeIf { NUMBERED_PAIR.matches(it) }
            else ->
                value
                    .removePrefix(PAIR)
                    .split('|')
                    .map(dictionaries::characterOfOldKey)
                    .takeIf { two -> two.size == 2 && two.all { it != null } }
                    ?.map { it!! }
                    ?.sorted()
                    ?.joinToString("|")
        }

    /** The [statement]'s value [from] made [into]: of a statement found saying [into] already, [from] goes. */
    private fun move(c: Connection, statement: Long, from: String, into: String) {
        val there =
            c.prepareStatement("SELECT 1 FROM work_statement_value WHERE statement = ? AND \"VALUE\" = ?").use { s ->
                s.setLong(1, statement)
                s.setString(2, into)
                s.executeQuery().use { it.next() }
            }
        val sql =
            if (there) "DELETE FROM work_statement_value WHERE statement = ? AND \"VALUE\" = ?"
            else "UPDATE work_statement_value SET \"VALUE\" = ? WHERE statement = ? AND \"VALUE\" = ?"
        c.prepareStatement(sql).use { s ->
            var at = 1
            if (!there) s.setString(at++, into)
            s.setLong(at++, statement)
            s.setString(at, from)
            s.executeUpdate()
        }
    }

    private companion object {
        /** The field of the pairings. */
        const val PAIRINGS = "pairings"

        /** The fields of the main and the secondary characters, and of the pairings. */
        val FACETS = listOf("characters", "secondary-characters", PAIRINGS)

        /** What a pairing kept before began with. */
        const val PAIR = "pair:"

        /** A pairing by the numbers of its two characters already. */
        val NUMBERED_PAIR = Regex("\\d+\\|\\d+")
    }
}
