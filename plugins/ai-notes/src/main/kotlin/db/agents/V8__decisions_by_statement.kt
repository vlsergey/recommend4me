package db.agents

import io.github.vlsergey.recommend4me.plugin.DictionariesBefore
import io.github.vlsergey.recommend4me.plugin.PluginMigration
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import java.sql.Connection
import org.slf4j.LoggerFactory
import tools.jackson.databind.json.JsonMapper

/** Index the statement numbers of existing decisions, including ones later undone. Keep the journal unchanged. */
@Suppress("ClassName")
class V8__decisions_by_statement : PluginMigration {
    override val version = "8"
    override val description = "decisions by statement"

    override fun migrate(connection: Connection, dictionaries: DictionariesBefore) {
        val total =
            connection.createStatement().use { s ->
                s.executeQuery("SELECT COUNT(*) FROM agent_decision").use { r ->
                    check(r.next())
                    r.getLong(1)
                }
            }
        val progress = LoggedProgress(LoggerFactory.getLogger(javaClass), "Decisions indexed by statement", total)
        val json = JsonMapper.builder().build()
        var last = 0L
        while (true) {
            val rows = next(connection, last)
            if (rows.isEmpty()) break
            index(connection, json, rows)
            connection.commit()
            last = rows.last().first
            progress.advance(rows.size.toLong())
        }
        progress.ended()
    }

    private fun next(c: Connection, after: Long): List<Pair<Long, String>> =
        c.prepareStatement("SELECT id, subject FROM agent_decision WHERE id > ? ORDER BY id LIMIT $BATCH").use { s ->
            s.setLong(1, after)
            s.executeQuery().use { r ->
                buildList { while (r.next()) add(r.getLong(1) to r.getString(2)) }
            }
        }

    /** A decision can cite the same statement twice. A restart can also encounter a previously committed batch. */
    private fun index(c: Connection, json: JsonMapper, rows: List<Pair<Long, String>>) {
        val sql = "MERGE INTO statement_decision (statement, decision) KEY (statement, decision) VALUES (?, ?)"
        c.prepareStatement(sql).use { s ->
            rows.forEach { (id, subject) ->
                val statements = json.readTree(subject).path("statements")
                if (statements.isArray) {
                    statements
                        .values()
                        .map { it.longValue() }
                        .distinct()
                        .forEach { number ->
                            s.setLong(1, number)
                            s.setLong(2, id)
                            s.addBatch()
                        }
                }
            }
            s.executeBatch()
        }
    }
}

private const val BATCH = 1000
