package db.dictionaries

import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V84__tag_answers_on_words_moved::class.java)

/**
 * THE USER'S ANSWERS ON THE TAGS GIVEN BY A WORD, MOVED TO THE NORMATIVE TAG OF THAT WORD (2026-12-10): answers typed
 * by name before the tags were normative kept the word as the value's key — "хогвартс", "ooc", "8 курс" — and the
 * answer's path wrote a key given to it unchecked since; the model of the tags read every such word as a tag of its own
 * and offered it to the works, named by itself, in no group, and an answer on it was refused as no tag. Of every word a
 * ✓, a ✕ or a "?" of the tags is on, the tag is the one a site's tag of that key or name, any case, is bound to — of
 * several, the one of the most works —, else the one named so, any case, by the user or by the names worked out of the
 * sites'. Every answer on the word moved to it — of a work answered on both, the newest standing, as a merge of two
 * tags keeps them —, the works dated anew so what reads the answers reads them again. A word of no tag, and a number of
 * no tag — a tag merged away, where it went no longer kept —, stays as it was, told in the log.
 */
@Suppress("ClassName")
class V84__tag_answers_on_words_moved : BaseJavaMigration() {

    override fun migrate(context: Context) {
        val c = context.connection
        val tags = HashSet<Long>()
        streamed(c, "SELECT id FROM normalized_tag") { tags += it.getLong(1) }
        // Of every key of the tags no tag has, the works answered on it
        val lost = HashMap<String, MutableSet<Long>>()
        TABLES.forEach { table ->
            streamed(c, "SELECT work, value_key FROM ${table.name} WHERE facet = '$FACET'") {
                val key = it.getString(2)
                if (key.toLongOrNull()?.let(tags::contains) != true) lost.getOrPut(key) { HashSet() } += it.getLong(1)
            }
        }
        lost.forEach { (key, works) ->
            val into = if (key.toLongOrNull() != null) null else tagOf(c, key.trim().lowercase())
            if (into == null) {
                log.warn("Answers of {} works on the tags' value '{}' left: no tag of that word", works.size, key)
                return@forEach
            }
            works.forEach { work -> TABLES.forEach { it.move(c, work, key, into.toString()) } }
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
            log.info("Answers of {} works on the tags' word '{}' moved to the tag {}", works.size, key, into)
        }
    }

    /**
     * The tag of the [word]: the one a site's tag of that key or name, any case, is bound to — of several, the one of
     * the most works —, else the one the user named so, else the one the sites' names make so; null of none.
     */
    private fun tagOf(c: Connection, word: String): Long? =
        first(
            c,
            "SELECT s.normalized FROM site_tag s JOIN normalized_tag t ON t.id = s.normalized " +
                "WHERE s.tag = ? OR LOWER(s.name) = ? ORDER BY s.works DESC, s.normalized LIMIT 1",
            listOf(word, word),
        )
            ?: first(c, "SELECT MIN(id) FROM normalized_tag WHERE LOWER(name) = ?", listOf(word))
            ?: first(
                c,
                "SELECT MIN(t.id) FROM tag_stat s JOIN normalized_tag t ON CAST(t.id AS VARCHAR) = s.tag " +
                    "WHERE LOWER(s.calculated_name) = ?",
                listOf(word),
            )

    /** The number of the first row of the [sql] of the [values], null of none or of a null. */
    private fun first(c: Connection, sql: String, values: List<String>): Long? =
        c.prepareStatement(sql).use { s ->
            values.forEachIndexed { k, v -> s.setString(k + 1, v) }
            s.executeQuery().use { r -> if (r.next()) r.getLong(1).takeIf { !r.wasNull() } else null }
        }

    /** A table of the user's answers on the works' values, its moment of the answer [said]. */
    private class AnswerTable(val name: String, private val said: String, private val named: Boolean) {
        /**
         * The answer of the [work] on the value [from] moved to the tag [into]: of a work answered on [into] too, the
         * newest of the two standing. A name kept with an answer is of a value the site does not name: a tag has its
         * own.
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
                val unnamed = if (named) ", name = NULL" else ""
                c.prepareStatement(
                        "UPDATE $name SET value_key = ?$unnamed WHERE work = ? AND facet = '$FACET' AND value_key = ?"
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
        /** The facet of the works' tags, its values the ids of the normalized tags. */
        const val FACET = "tags"

        /** The user's answers: ✓ and ✕, and "?". */
        val TABLES =
            listOf(
                AnswerTable("work_facet_correction", "corrected_at", named = true),
                AnswerTable("work_facet_unknown", "said_at", named = false),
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
