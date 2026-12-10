package db.dictionaries

import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.time.OffsetDateTime
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.jooq.DSLContext
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V86__normalized_characters_made::class.java)

/**
 * THE NORMALIZED CHARACTERS MADE OF EVERY ENTRY OF THE CATALOGUES THE DICTIONARY KEEPS (owner, 2026-12-10: "it must
 * make an id for every character that can be marked"): every entry of the universes' characters — a catalogue and its
 * id, whichever universes have it — is bound to a character of its own, the entries the dictionary keeps merged into
 * another (universe_character.main_id, #158) one character with it, in whichever universe they were merged. The name
 * the user gave an entry, kept in the user's preferences ([preferences], `catalogue_entity_rename`), is its character's
 * — of several entries of one character, the name of the one the others are merged into first. The preferences are only
 * read: a universe is named there still. Done a portion of [PORTION] characters at a time, told in the log.
 */
@Suppress("ClassName")
class V86__normalized_characters_made(private val preferences: DSLContext) : BaseJavaMigration() {

    override fun migrate(context: Context) {
        val c = context.connection
        val groups = groupsOf(c)
        if (groups.isEmpty()) return
        val names = namesOf(groups)
        var next = first(c, "SELECT COALESCE(MAX(id), 0) + 1 AS free FROM normalized_character")
        val started = System.currentTimeMillis()
        groups.chunked(PORTION).forEachIndexed { k, portion ->
            val made = c.prepareStatement("INSERT INTO normalized_character (id, name, named_at) VALUES (?, ?, ?)")
            val bound = c.prepareStatement("INSERT INTO character_entry (source, entry, normalized) VALUES (?, ?, ?)")
            made.use {
                bound.use {
                    portion.forEach { group ->
                        val id = next++
                        val named = group.firstNotNullOfOrNull { names[it] }
                        made.batched(id, named?.first, named?.second)
                        group.forEach { (catalogue, entry) -> bound.batched(catalogue, entry, id) }
                    }
                    made.executeBatch()
                    bound.executeBatch()
                }
            }
            val done = minOf((k + 1) * PORTION, groups.size)
            log.info(
                "Normalized characters made of {} of {} characters in {} s",
                done,
                groups.size,
                (System.currentTimeMillis() - started) / MILLIS,
            )
        }
        c.createStatement().use { it.execute("ALTER TABLE normalized_character ALTER COLUMN id RESTART WITH $next") }
        val named = groups.count { g -> g.any { it in names } }
        log.info("{} names the user gave characters are their normalized characters'", named)
    }

    /**
     * Every entry of the universes' characters, grouped by the character it is: an entry merged into another in any
     * universe one character with it, the one merged into first in its group.
     */
    private fun groupsOf(c: Connection): List<List<Pair<String, String>>> {
        val parent = LinkedHashMap<Pair<String, String>, Pair<String, String>>()
        fun root(e: Pair<String, String>): Pair<String, String> {
            var r = e
            while (parent.getValue(r) != r) r = parent.getValue(r)
            parent[e] = r
            return r
        }
        val merged = ArrayList<Pair<Pair<String, String>, Pair<String, String>>>()
        streamed(c, "SELECT DISTINCT catalogue, character_id, main_id FROM universe_character") {
            val entry = it.getString("catalogue") to it.getString("character_id")
            parent.putIfAbsent(entry, entry)
            it.getString("main_id")?.let { main -> merged += entry to (entry.first to main) }
        }
        merged.forEach { (entry, main) ->
            parent.putIfAbsent(main, main)
            val a = root(entry)
            val b = root(main)
            // The one merged into stands for the group
            if (a != b) parent[a] = b
        }
        val mains = merged.map { it.second }.toSet()
        return parent.keys.groupBy(::root).values.map { group -> group.sortedBy { it !in mains } }
    }

    /**
     * The names the user gave the entries of the [groups] in the user's preferences, with when: entry to name and the
     * moment.
     */
    private fun namesOf(groups: List<List<Pair<String, String>>>): Map<Pair<String, String>, Pair<String, Any?>> {
        val entries = groups.flatten().toSet()
        return preferences
            .fetch("SELECT catalogue, entity, name, renamed_at FROM catalogue_entity_rename")
            .mapNotNull { r ->
                val entry = r.get("CATALOGUE", String::class.java) to r.get("ENTITY", String::class.java)
                if (entry !in entries) null
                else entry to (r.get("NAME", String::class.java) to r.get("RENAMED_AT", OffsetDateTime::class.java))
            }
            .toMap()
    }

    private companion object {
        /** The characters made and bound to their entries in one portion of the migration. */
        const val PORTION = 5000

        /** Milliseconds in a second. */
        const val MILLIS = 1000

        /** The number the [sql] gives, of its first row and column. */
        fun first(c: Connection, sql: String): Long =
            c.createStatement().use { s ->
                s.executeQuery(sql).use { r ->
                    r.next()
                    r.getLong("free")
                }
            }

        /** The statement given the [values] of its parameters, in their order, added to its batch. */
        fun PreparedStatement.batched(vararg values: Any?) {
            values.forEachIndexed { k, v -> setObject(k + 1, v) }
            addBatch()
        }

        /** Every row of the [sql] of the connection [c], one at a time. */
        fun streamed(c: Connection, sql: String, row: (ResultSet) -> Unit) =
            c.createStatement().use { s -> s.executeQuery(sql).use { rs -> while (rs.next()) row(rs) } }
    }
}
