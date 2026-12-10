package db.dictionaries

import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.Statement
import java.time.OffsetDateTime
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V87__character_answers_numbered::class.java)

/**
 * THE USER'S ANSWERS ON THE CHARACTERS AND THE PAIRINGS BY THE NUMBERS OF THE NORMALIZED CHARACTERS (owner, 2026-12-10:
 * "everything in the API and in the models to the ids of the characters"): a ✓, a ✕ or a "?" of the main or the
 * secondary characters on an entry of a catalogue ("wikidata:Q42") or an original character ("oc:female") is on the
 * character of that entry ([OldCharacterKeys]) — an entry of the catalogue no character is of now given one of its own
 * —, one on a word the user typed on the character the user named so, any case, else on a new one of that name; one of
 * the pairings "pair:<a>|<b>" on "<a>|<b>" of the two numbers, the lesser first. Every answer moved so — of a work
 * answered on both, the newest standing, as a merge of two tags keeps them; the marks of a character with its answer —,
 * the works dated anew so what reads the answers reads them again. A pairing of no two characters stays as it was, told
 * in the log.
 */
@Suppress("ClassName")
class V87__character_answers_numbered : BaseJavaMigration() {

    override fun migrate(context: Context) {
        val c = context.connection
        val started = System.nanoTime()
        val keys = OldCharacterKeys(c)
        val made = HashMap<String, Long>()
        // Of every value of the characters and the pairings answered on, the name the user typed it by
        val values = LinkedHashMap<Pair<String, String>, String?>()
        TABLES.forEach { t ->
            streamed(c, "SELECT facet, value_key, ${t.nameOf} AS name FROM ${t.name} WHERE facet IN $FACETS") {
                // A name kept by any of its answers; none, a null kept (no merge: it takes no null)
                val value = it.getString("facet") to it.getString("value_key")
                values[value] = values[value] ?: it.getString("name")
            }
        }
        val works = HashSet<Long>()
        var done = 0
        values.forEach { (value, name) ->
            val (facet, key) = value
            val into = numbered(c, keys, made, facet, key, name)
            if (into == null) log.warn("The answers on the {} '{}' left: no two characters of it", facet, key)
            else if (into != key) TABLES.forEach { works += it.move(c, facet, key, into) }
            if (++done % PROGRESS == 0)
                log.info("Answers on {} of {} characters and pairings numbered", done, values.size)
        }
        dated(c, works)
        log.info(
            "Answers on {} characters and pairings of {} works numbered, {} characters made, in {} ms",
            values.size,
            works.size,
            made.size,
            (System.nanoTime() - started) / NANOS_IN_MS,
        )
    }

    /** The key of the [facet] the old [key] is now: the numbers of its characters; null of a pairing of no two. */
    private fun numbered(
        c: Connection,
        keys: OldCharacterKeys,
        made: MutableMap<String, Long>,
        facet: String,
        key: String,
        name: String?,
    ): String? =
        when {
            facet != PAIRINGS -> key.takeIf(::isNumber) ?: characterOf(c, keys, made, key, name).toString()
            !key.startsWith(PAIR) -> key.takeIf { NUMBERED_PAIR.matches(it) }
            else ->
                key.removePrefix(PAIR)
                    .split('|')
                    .takeIf { it.size == 2 }
                    ?.map { characterOf(c, keys, made, it, null) }
                    ?.sorted()
                    ?.joinToString("|")
        }

    /**
     * The character of the old [key]: of its entry, or the one the user named so; else one made ([madeOf]), remembered
     * in [made] by the word.
     */
    private fun characterOf(
        c: Connection,
        keys: OldCharacterKeys,
        made: MutableMap<String, Long>,
        key: String,
        name: String?,
    ): Long =
        if (isNumber(key)) key.toLong()
        else
            made[key.trim().lowercase()]
                ?: keys.characterOfOldKey(key)
                ?: madeOf(c, keys, key, name).also { made[key.trim().lowercase()] = it }

    /**
     * A character made of the old [key] answered on and of no character: of an entry of the catalogue, bound to it; of
     * a word, named by it as the user typed it ([name]).
     */
    private fun madeOf(c: Connection, keys: OldCharacterKeys, key: String, name: String?): Long {
        val entry = keys.ofEntry(key)
        val id =
            c.prepareStatement(
                    "INSERT INTO normalized_character (name, named_at) VALUES (?, ?)",
                    Statement.RETURN_GENERATED_KEYS,
                )
                .use { s ->
                    s.setString(1, if (entry == null) (name ?: key).trim().take(NAME_WIDTH) else null)
                    s.setObject(2, if (entry == null) OffsetDateTime.now() else null)
                    s.executeUpdate()
                    s.generatedKeys.use { r ->
                        r.next()
                        r.getLong(1)
                    }
                }
        if (entry != null)
            c.prepareStatement("INSERT INTO character_entry (source, entry, normalized) VALUES (?, ?, ?)").use {
                it.bound(entry.first, entry.second, id).executeUpdate()
            }
        log.info("The character {} made of '{}', answered on and of no character", id, key)
        return id
    }

    /** The works whose answers moved dated anew: what reads the answers reads them again. */
    private fun dated(c: Connection, works: Set<Long>) =
        c.prepareStatement(
                "UPDATE normalized_work SET changed_at = CURRENT_TIMESTAMP, answers_at = CURRENT_TIMESTAMP WHERE id = ?"
            )
            .use { s ->
                works.forEach { work ->
                    s.setLong(1, work)
                    s.addBatch()
                }
                s.executeBatch()
            }

    /**
     * A table of the user's answers on the works' values, its moment of the answer [said]; [nameOf] the name kept with
     * one, or NULL; [marked]: of ✓ and ✕, the marks of the characters on them.
     */
    private class AnswerTable(val name: String, private val said: String, val nameOf: String, val marked: Boolean) {
        /**
         * Every answer of the [facet] on the value [from] moved to [into]: of a work answered on [into] too, the newest
         * of the two standing. The works whose answers moved.
         */
        fun move(c: Connection, facet: String, from: String, into: String): Set<Long> {
            val works = HashSet<Long>()
            c.prepareStatement("SELECT work FROM $name WHERE facet = ? AND value_key = ?").use { s ->
                s.bound(facet, from).executeQuery().use { r -> while (r.next()) works += r.getLong(1) }
            }
            works.forEach { work -> moveOf(c, work, facet, from, into) }
            return works
        }

        private fun moveOf(c: Connection, work: Long, facet: String, from: String, into: String) {
            val both =
                "SELECT value_key FROM $name WHERE work = ? AND facet = ? AND value_key IN (?, ?) " +
                    "ORDER BY $said DESC, value_key = ? DESC"
            val newest =
                c.prepareStatement(both).use { s ->
                    s.bound(work, facet, from, into, into).executeQuery().use { r ->
                        if (r.next()) r.getString(1) else null
                    }
                } ?: return
            if (newest == into) {
                delete(c, work, facet, from)
                return
            }
            delete(c, work, facet, into)
            if (marked) {
                // The marks refer to their answer: the answer written anew first, the marks moved to it, the old gone
                c.prepareStatement(
                        "INSERT INTO $name (work, facet, value_key, added, name, corrected_at, said_by) " +
                            "SELECT work, facet, ?, added, NULL, corrected_at, said_by FROM $name " +
                            "WHERE work = ? AND facet = ? AND value_key = ?"
                    )
                    .use { it.bound(into, work, facet, from).executeUpdate() }
                c.prepareStatement(
                        "UPDATE work_character_mark SET value_key = ? WHERE work = ? AND facet = ? AND value_key = ?"
                    )
                    .use { it.bound(into, work, facet, from).executeUpdate() }
                delete(c, work, facet, from)
            } else
                c.prepareStatement("UPDATE $name SET value_key = ? WHERE work = ? AND facet = ? AND value_key = ?")
                    .use { it.bound(into, work, facet, from).executeUpdate() }
        }

        /** The answer of the [work] on the [value] gone, the marks on it first. */
        private fun delete(c: Connection, work: Long, facet: String, value: String) {
            if (marked)
                c.prepareStatement("DELETE FROM work_character_mark WHERE work = ? AND facet = ? AND value_key = ?")
                    .use { it.bound(work, facet, value).executeUpdate() }
            c.prepareStatement("DELETE FROM $name WHERE work = ? AND facet = ? AND value_key = ?").use {
                it.bound(work, facet, value).executeUpdate()
            }
        }
    }

    private companion object {
        /** The facet of the pairings. */
        const val PAIRINGS = "pairings"

        /** The facets of the characters and of the pairings, as SQL lists them. */
        const val FACETS = "('characters', 'secondary-characters', '$PAIRINGS')"

        /** What a pairing kept before began with. */
        const val PAIR = "pair:"

        /** A pairing by the numbers of its two characters already. */
        val NUMBERED_PAIR = Regex("\\d+\\|\\d+")

        /** The width of the column of the name the user gives a character (VARCHAR(1000)): a longer one is cut. */
        const val NAME_WIDTH = 1000

        /** How many values are numbered between two lines of the log. */
        const val PROGRESS = 1000

        const val NANOS_IN_MS = 1_000_000L

        /** The user's answers: ✓ and ✕ with the names kept with them and the marks on them, and "?". */
        val TABLES =
            listOf(
                AnswerTable("work_facet_correction", "corrected_at", "name", marked = true),
                AnswerTable("work_facet_unknown", "said_at", "NULL", marked = false),
            )

        /** Whether the [key] is a number written out as numbers are. */
        fun isNumber(key: String) = key.toLongOrNull()?.toString() == key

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
