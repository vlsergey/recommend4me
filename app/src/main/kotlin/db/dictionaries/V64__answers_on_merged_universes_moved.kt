package db.dictionaries

import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.ResultSet
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V64__answers_on_merged_universes_moved::class.java)

/** A source of the sites' fandoms a migration of the dictionaries reads: its id, its file, its facet of the fandoms. */
class FandomSourceFile(val id: String, val file: Path, val facet: String)

/**
 * THE USER'S ANSWERS ON A UNIVERSE MERGED AWAY BEFORE A MERGE MOVED THEM, MOVED NOW (owner, 2026-12-04: "universe 4131
 * is still offered on works all day"): a merge of two universes moves the user's answers on the one that goes to the
 * one that stays since 2026-11-18 (03bed15a); the universes merged before it left their answers — ✓, ✕ and "?" — on a
 * value no universe has, read by the model of the universes as a universe of its own and offered with no name
 * (ficbook's "Ladybug & Cat Noir" works answered 4131, its fandom merged into 8065 on 2026-11-17). The universe that
 * took one's place is the one the sites' fandoms of the works answered on it are bound to now: of every source's file
 * [sources] — opened by a connection of its own and closed before the application opens it — the fandoms of those
 * works' items, read by the bindings of the dictionaries. Of one such universe, every answer of the value gone moved to
 * it — of a work answered on both, the newest standing, as a merge keeps them —, the works dated anew so what reads the
 * answers reads them again; of none or several, the answers stay as they were, told in the log.
 */
@Suppress("ClassName")
class V64__answers_on_merged_universes_moved(private val sources: List<FandomSourceFile>) : BaseJavaMigration() {

    override fun migrate(context: Context) {
        val c = context.connection
        val universes = HashSet<String>()
        streamed(c, "SELECT id FROM fandom") { universes += it.getLong(1).toString() }
        // Of every value of the universes no universe has, the works answered on it
        val lost = HashMap<String, MutableSet<Long>>()
        TABLES.forEach { table ->
            streamed(c, "SELECT work, value_key FROM ${table.name} WHERE facet = '$FACET'") {
                val value = it.getString(2)
                if (value !in universes) lost.getOrPut(value) { HashSet() } += it.getLong(1)
            }
        }
        if (lost.isEmpty()) return
        val universesOf = universesOfWorks(c, lost.values.flatMapTo(HashSet()) { it })
        lost.forEach { (value, works) ->
            val now = works.flatMapTo(HashSet()) { universesOf[it].orEmpty() }
            val into = now.singleOrNull()
            if (into == null) {
                log.warn("Answers on universe {} no universe has left: its works are of the universes {}", value, now)
                return@forEach
            }
            works.forEach { work -> TABLES.forEach { it.move(c, work, value, into.toString()) } }
            c.prepareStatement(
                    "UPDATE normalized_work SET changed_at = CURRENT_TIMESTAMP, answers_at = CURRENT_TIMESTAMP " +
                        "WHERE id = ?"
                )
                .use { s ->
                    works.forEach { work ->
                        s.setLong(1, work)
                        s.addBatch()
                    }
                    s.executeBatch()
                }
            log.info("Answers of {} works on universe {}, merged away, moved to universe {}", works.size, value, into)
        }
    }

    /** Of the [works], the universes the sites' fandoms of their items are bound to. */
    private fun universesOfWorks(c: Connection, works: Set<Long>): Map<Long, Set<Long>> {
        val workOf = HashMap<Pair<String, Long>, Long>()
        streamed(c, "SELECT source, item, normalized FROM site_work") {
            val work = it.getLong("normalized")
            if (work in works) workOf[it.getString("source") to it.getLong("item")] = work
        }
        val bound = HashMap<Pair<String, String>, Long>()
        streamed(c, "SELECT source, site_key, fandom FROM fandom_site") {
            bound[it.getString("source") to it.getString("site_key")] = it.getLong("fandom")
        }
        val out = HashMap<Long, MutableSet<Long>>()
        sources
            .filter { Files.exists(Path.of("${it.file}.mv.db")) }
            .forEach { s ->
                val items = workOf.keys.filter { it.first == s.id }.map { it.second }
                fandomsOf(s, items).forEach { (item, key) ->
                    bound[s.id to key]?.let { out.getOrPut(workOf.getValue(s.id to item)) { HashSet() } += it }
                }
            }
        return out
    }

    /** Of the [items] of the source [s], every fandom of its site with its item, read of its file. */
    private fun fandomsOf(s: FandomSourceFile, items: List<Long>): List<Pair<Long, String>> {
        if (items.isEmpty()) return emptyList()
        return fileOf(s.file).use { f ->
            f.prepareStatement("SELECT item_id, value_key FROM item_facet WHERE facet = ? AND item_id = ?").use { st ->
                items.flatMap { item ->
                    st.bound(s.facet, item).executeQuery().use { r ->
                        buildList { while (r.next()) add(item to r.getString("value_key")) }
                    }
                }
            }
        }
    }

    /** A table of the user's answers on the works' values, its moment of the answer [said]. */
    private class AnswerTable(val name: String, private val said: String) {
        /**
         * The answer of the [work] on the universe [from] moved to [into]: of a work answered on [into] too, the newest
         * of the two standing.
         */
        fun move(c: Connection, work: Long, from: String, into: String) {
            val both =
                "SELECT value_key FROM $name WHERE work = ? AND facet = '$FACET' AND value_key IN (?, ?) " +
                    "ORDER BY $said DESC, value_key = ? DESC"
            val newest =
                c.prepareStatement(both).use { s ->
                    s.bound(work, from, into, into).executeQuery().use { r ->
                        if (r.next()) r.getString("value_key") else null
                    }
                } ?: return
            if (newest == into) delete(c, work, from)
            else {
                delete(c, work, into)
                c.prepareStatement(
                        "UPDATE $name SET value_key = ? WHERE work = ? AND facet = '$FACET' AND value_key = ?"
                    )
                    .use { it.bound(into, work, from).executeUpdate() }
            }
        }

        private fun delete(c: Connection, work: Long, value: String) =
            c.prepareStatement("DELETE FROM $name WHERE work = ? AND facet = '$FACET' AND value_key = ?").use {
                it.bound(work, value).executeUpdate()
            }
    }

    private companion object {
        /** The facet of the works' universes, its values the ids of the normalized fandoms. */
        const val FACET = "universe"

        /** The user's answers: ✓ and ✕, and "?". */
        val TABLES =
            listOf(AnswerTable("work_facet_correction", "corrected_at"), AnswerTable("work_facet_unknown", "said_at"))

        fun fileOf(file: Path): Connection =
            DriverManager.getConnection(
                "jdbc:h2:file:${file.toAbsolutePath().toString().replace('\\', '/')};DB_CLOSE_ON_EXIT=FALSE",
                "sa",
                "",
            )

        /** The statement given the [values] of its parameters, in their order. */
        fun PreparedStatement.bound(vararg values: Any?): PreparedStatement {
            values.forEachIndexed { k, v -> setObject(k + 1, v) }
            return this
        }

        /** Every row of the [sql] of the connection [c], one at a time. */
        fun streamed(c: Connection, sql: String, row: (ResultSet) -> Unit) =
            c.createStatement().use { s -> s.executeQuery(sql).use { rs -> while (rs.next()) row(rs) } }
    }
}
