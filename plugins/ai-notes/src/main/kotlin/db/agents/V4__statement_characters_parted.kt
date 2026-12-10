package db.agents

import io.github.vlsergey.recommend4me.plugin.DictionariesBefore
import io.github.vlsergey.recommend4me.plugin.PluginMigration
import java.sql.Connection
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V4__statement_characters_parted::class.java)

/**
 * THE CHARACTERS THE STATEMENTS WERE FOUND SAYING, AS THEY WERE BEFORE "BASED ON" MADE THEM ONE (2026-12-10): the
 * dictionaries' V88 merged every character of Wikidata into the one it is based on, Captain America and Bizarro into
 * Superman, and the plugin moved the values of the statements with every merge; the dictionaries' V89 parted the
 * characters again, as the backup a start took before V88 has them. Of every statement of the main and the secondary
 * characters and of the pairings kept then and now, its values are those the plugin's file of that backup keeps
 * ([DictionariesBefore.backedUpBefore]) — their numbers the characters' own again. A statement found since stays as it
 * is; a file V88 never ran on is left as it is.
 */
@Suppress("ClassName")
class V4__statement_characters_parted : PluginMigration {
    override val version = "4"
    override val description = "statement characters parted"

    override fun migrate(connection: Connection, dictionaries: DictionariesBefore) {
        val before = dictionaries.backedUpBefore(V88, DATABASE, ::valuesOf) ?: return
        val now = valuesOf(connection)
        val changed =
            now.keys.filter { statement ->
                statement in before && valueSet(before, statement) != valueSet(now, statement)
            }
        changed.forEach { statement -> restored(connection, statement, before.getValue(statement)) }
        log.info("The values of {} statements of the characters back as they were before V88", changed.size)
    }

    /** Every statement of the characters and the pairings, and its values, each a row by its columns. */
    private fun valuesOf(c: Connection): Map<Long, List<Map<String, Any?>>> {
        val out = HashMap<Long, MutableList<Map<String, Any?>>>()
        c.prepareStatement("SELECT id FROM work_statement WHERE facet IN (?, ?, ?)").use { s ->
            FACETS.forEachIndexed { k, f -> s.setString(k + 1, f) }
            s.executeQuery().use { r -> while (r.next()) out[r.getLong(1)] = ArrayList() }
        }
        c.createStatement().use { s ->
            s.executeQuery("SELECT * FROM work_statement_value").use { r ->
                val columns = (1..r.metaData.columnCount).map { r.metaData.getColumnName(it).uppercase() }
                while (r.next()) {
                    val row = columns.associateWith { r.getObject(it) }
                    out[(row.getValue(STATEMENT) as Number).toLong()]?.add(row)
                }
            }
        }
        return out
    }

    /** The values the [statement] was found saying, by their values alone. */
    private fun valueSet(of: Map<Long, List<Map<String, Any?>>>, statement: Long): Set<Any?> =
        of.getValue(statement).mapTo(HashSet()) { it[VALUE] }

    /** The values of the [statement] written as the [rows] of the backup have them. */
    private fun restored(c: Connection, statement: Long, rows: List<Map<String, Any?>>) {
        c.prepareStatement("DELETE FROM work_statement_value WHERE statement = ?").use { s ->
            s.setLong(1, statement)
            s.executeUpdate()
        }
        rows.forEach { row ->
            val columns = row.keys.toList()
            c.prepareStatement(
                    "INSERT INTO work_statement_value (${columns.joinToString { "\"$it\"" }}) " +
                        "VALUES (${columns.joinToString { "?" }})"
                )
                .use { s ->
                    columns.forEachIndexed { k, column -> s.setObject(k + 1, row[column]) }
                    s.executeUpdate()
                }
        }
    }

    private companion object {
        /** The plugin's database file. */
        const val DATABASE = "agents"

        /** The dictionaries' migration that merged the characters. */
        const val V88 = "88"

        const val STATEMENT = "STATEMENT"
        const val VALUE = "VALUE"

        /** The fields of the main and the secondary characters, and of the pairings. */
        val FACETS = listOf("characters", "secondary-characters", "pairings")
    }
}
