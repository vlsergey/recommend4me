package db.dictionaries

import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.Statement
import java.time.OffsetDateTime
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(CharactersParted::class.java)

/**
 * THE NORMALIZED CHARACTERS MERGED SINCE A BACKUP PARTED AS THEY WERE IN IT ([before]): of every character of the
 * dictionaries [c] whose entries were of two characters or more in the backup — or are entries the backup did not know,
 * merged with others since —, every entry back on the number it had, that number made again with its name where it
 * went, a new entry given one of its own; and every answer of the user on the main and the secondary characters and on
 * the pairings of those characters — the ✓, the ✕, the "?" and the marks — back as the backup keeps it, those given
 * after [merged], the time the merging began, kept as they are and told in the log. The works whose answers changed
 * dated anew, so what reads the answers reads them again.
 */
internal class CharactersParted(
    private val c: Connection,
    private val before: Connection,
    private val merged: OffsetDateTime,
) {

    fun part() {
        val was = entries(before)
        val now = entries(c)
        // Of every character of now, its entries — each told by the number it had, or by itself when new
        val parted =
            now.entries.groupBy({ it.value }, { it.key }).filterValues { es ->
                es.map { e -> was[e] ?: e }.distinct().size > 1
            }
        if (parted.isEmpty()) {
            log.info("No character was merged since the backup")
            return
        }
        val numbers = parted.values.flatten().mapNotNullTo(HashSet()) { was[it] }
        val kept = parted.keys.mapTo(HashSet()) { it.toString() }
        val answers = TABLES.associateWith { t -> t.read(before, numbers.mapTo(HashSet()) { it.toString() }) }
        val works = HashSet<Long>()
        TABLES.forEach { t -> works += t.clear(c, kept, merged) }
        val made = characters(parted, was, numbers)
        TABLES.forEach { t -> works += t.write(c, answers.getValue(t)) }
        dated(works)
        log.info(
            "{} characters parted into {} as the backup has them, {} new entries given characters of their own; " +
                "the answers of {} works back as they were",
            parted.size,
            numbers.size,
            made,
            works.size,
        )
    }

    /**
     * Every entry of the [parted] characters back on its number of the backup ([was]), the [numbers] made again or
     * named as they were; a new entry on the number it is of, when no entry of the backup is, else on one made for it.
     * How many characters were made for the new entries.
     */
    private fun characters(parted: Map<Long, List<Entry>>, was: Map<Entry, Long>, numbers: Set<Long>): Int {
        restored(numbers)
        var made = 0
        val move = c.prepareStatement("UPDATE character_entry SET normalized = ? WHERE source = ? AND entry = ?")
        move.use { s ->
            parted.forEach { (number, entries) ->
                var free = number !in numbers
                entries.forEach { e ->
                    val into =
                        was[e]
                            ?: if (free) number.also { free = false }
                            else {
                                made++
                                made()
                            }
                    s.bound(into, e.source, e.entry).executeUpdate()
                }
                if (free) gone(number)
            }
        }
        return made
    }

    /** The [numbers] of the backup made again with their names, or named as they were. */
    private fun restored(numbers: Set<Long>) {
        val names = HashMap<Long, Pair<String?, Any?>>()
        before.prepareStatement("SELECT name, named_at FROM normalized_character WHERE id = ?").use { s ->
            numbers.forEach { n ->
                s.bound(n).executeQuery().use { r ->
                    if (r.next()) names[n] = r.getString("name") to r.getObject("named_at")
                }
            }
        }
        names.forEach { (n, named) ->
            val there =
                c.prepareStatement("SELECT 1 FROM normalized_character WHERE id = ?").use { s ->
                    s.bound(n).executeQuery().use { it.next() }
                }
            val sql =
                if (there) "UPDATE normalized_character SET name = ?, named_at = ? WHERE id = ?"
                else "INSERT INTO normalized_character (name, named_at, id) VALUES (?, ?, ?)"
            c.prepareStatement(sql).use { it.bound(named.first, named.second, n).executeUpdate() }
        }
    }

    /** A new character of no name. */
    private fun made(): Long =
        c.prepareStatement("INSERT INTO normalized_character (name) VALUES (NULL)", Statement.RETURN_GENERATED_KEYS)
            .use { s ->
                s.executeUpdate()
                s.generatedKeys.use { r ->
                    r.next()
                    r.getLong(1)
                }
            }

    /** The character [number] none of whose entries is left gone, but an answer given since the merging is on it. */
    private fun gone(number: Long) {
        val on = TABLES.any { t -> t.on(c, number.toString()) }
        if (on) log.warn("The character {} of no entry left: answers given since the merging are on it", number)
        else
            c.prepareStatement("DELETE FROM normalized_character WHERE id = ?").use { it.bound(number).executeUpdate() }
    }

    /** The works whose answers changed dated anew: what reads the answers reads them again. */
    private fun dated(works: Set<Long>) =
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

    /** Every entry of a catalogue and the number of its character, of the dictionaries [of]. */
    private fun entries(of: Connection): Map<Entry, Long> {
        val out = HashMap<Entry, Long>()
        streamed(of, "SELECT source, entry, normalized FROM character_entry") { r ->
            out[Entry(r.getString("source"), r.getString("entry"))] = r.getLong("normalized")
        }
        return out
    }

    /** An entry of a catalogue. */
    private data class Entry(val source: String, val entry: String)

    private companion object {
        val TABLES =
            listOf(
                PartedAnswers("work_facet_correction", "corrected_at", marked = true),
                PartedAnswers("work_facet_unknown", "said_at", marked = false),
            )
    }
}

/**
 * A table of the user's answers on the works' values, its moment of the answer [said]; [marked]: of ✓ and ✕, the marks
 * of the characters on them (`work_character_mark`), restored with them.
 */
internal class PartedAnswers(private val name: String, private val said: String, private val marked: Boolean) {

    /** The answers kept in the dictionaries [of] on the characters [numbers] and on their pairings, a row a map. */
    fun read(of: Connection, numbers: Set<String>): Rows {
        val answers = rows(of, "SELECT * FROM $name WHERE facet IN $FACETS") { involves(it, numbers) }
        val marks =
            if (marked) rows(of, "SELECT * FROM work_character_mark WHERE facet IN $FACETS") { involves(it, numbers) }
            else emptyList()
        return Rows(answers, marks)
    }

    /**
     * The answers on the characters [numbers] and on their pairings, given before [merged], gone with their marks; the
     * ones given since told in the log and kept. The works of the answers gone.
     */
    fun clear(c: Connection, numbers: Set<String>, merged: OffsetDateTime): Set<Long> {
        val all = rows(c, "SELECT * FROM $name WHERE facet IN $FACETS") { involves(it, numbers) }
        val (since, older) = all.partition { (it.getValue(said.uppercase()) as OffsetDateTime).isAfter(merged) }
        since.forEach { log.warn("Given since the merging, kept as it is: {} {}", name, it) }
        older.forEach { row ->
            val key = arrayOf(row["WORK"], row["FACET"], row["VALUE_KEY"])
            if (marked)
                c.prepareStatement("DELETE FROM work_character_mark WHERE work = ? AND facet = ? AND value_key = ?")
                    .use { it.bound(*key).executeUpdate() }
            c.prepareStatement("DELETE FROM $name WHERE work = ? AND facet = ? AND value_key = ?").use {
                it.bound(*key).executeUpdate()
            }
        }
        return older.mapTo(HashSet()) { (it.getValue("WORK") as Number).toLong() }
    }

    /** The answers [rows] written as they were, but where an answer on the value is given since; their works. */
    fun write(c: Connection, rows: Rows): Set<Long> {
        val written = rows.answers.filter { row -> inserted(c, name, row, KEY) }
        val keys = written.mapTo(HashSet()) { row -> KEY.map { row[it] } }
        rows.marks.filter { row -> KEY.map { row[it] } in keys }.forEach { row -> inserted(c, MARKS, row, MARK_KEY) }
        return written.mapTo(HashSet()) { (it.getValue("WORK") as Number).toLong() }
    }

    /** Whether an answer on the value [value] is kept now, of whichever work. */
    fun on(c: Connection, value: String): Boolean =
        rows(c, "SELECT * FROM $name WHERE facet IN $FACETS") { involves(it, setOf(value)) }.isNotEmpty()

    /** The answers of the user restored: those to write, and the marks of the characters on them. */
    class Rows(val answers: List<Map<String, Any?>>, val marks: List<Map<String, Any?>>)

    private companion object {
        const val MARKS = "work_character_mark"
        const val PAIRINGS = "pairings"
        const val FACETS = "('characters', 'secondary-characters', '$PAIRINGS')"
        val KEY = listOf("WORK", "FACET", "VALUE_KEY")
        val MARK_KEY = KEY + "TAG"

        /** Whether the answer of the [row] is on one of the characters [numbers], alone or in a pairing. */
        fun involves(row: Map<String, Any?>, numbers: Set<String>): Boolean {
            val value = row.getValue("VALUE_KEY") as String
            return if (row["FACET"] == PAIRINGS) value.split('|').any(numbers::contains) else value in numbers
        }

        /** Every row of the [sql] the [filter] takes, by its columns' names. */
        fun rows(c: Connection, sql: String, filter: (Map<String, Any?>) -> Boolean): List<Map<String, Any?>> {
            val out = ArrayList<Map<String, Any?>>()
            streamed(c, sql) { r -> rowOf(r).takeIf(filter)?.let(out::add) }
            return out
        }

        fun rowOf(r: ResultSet): Map<String, Any?> =
            (1..r.metaData.columnCount).associate { k -> r.metaData.getColumnName(k).uppercase() to r.getObject(k) }

        /** The [row] written into the [table] when none of its [key] is there; whether it was. */
        fun inserted(c: Connection, table: String, row: Map<String, Any?>, key: List<String>): Boolean {
            val where = key.joinToString(" AND ") { "$it = ?" }
            val there =
                c.prepareStatement("SELECT 1 FROM $table WHERE $where").use { s ->
                    s.bound(*key.map { row[it] }.toTypedArray()).executeQuery().use { it.next() }
                }
            if (there) return false
            val columns = row.keys.toList()
            c.prepareStatement(
                    "INSERT INTO $table (${columns.joinToString()}) VALUES (${columns.joinToString { "?" }})"
                )
                .use { it.bound(*columns.map { k -> row[k] }.toTypedArray()).executeUpdate() }
            return true
        }
    }
}

/** The statement given the [values] of its parameters, in their order. */
private fun PreparedStatement.bound(vararg values: Any?): PreparedStatement {
    values.forEachIndexed { k, v -> setObject(k + 1, v) }
    return this
}
