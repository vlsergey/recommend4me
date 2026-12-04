package db.dictionaries

import java.sql.Connection
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger("db.dictionaries.V63")

/**
 * THE UNIVERSES AND THE NORMALIZED FANDOMS DELETE NOTHING BY THEMSELVES (#38; owner, 2026-12-04: "I fear permission to
 * delete blindly may lead to some global problem — at the level of the DBMS DELETE CASCADE is forbidden"): every
 * foreign key of the tables of the universes' entries, their characters and the user's words on them, and of the
 * normalized fandoms' entries and relations, that deleted its rows with the row it refers to, made one that refuses
 * that delete instead — the code deletes what it means to, after the user saw how much goes. The keys are found by what
 * the database tells of them, their names being the database's own: of an older file other than of a new one.
 */
@Suppress("ClassName")
class V63__universe_deletes_restricted : BaseJavaMigration() {
    override fun migrate(context: Context) {
        val c = context.connection
        val keys = cascading(c)
        c.createStatement().use { s ->
            keys.forEach { k ->
                s.execute("ALTER TABLE \"${k.table}\" DROP CONSTRAINT \"${k.name}\"")
                s.execute(
                    "ALTER TABLE \"${k.table}\" ADD CONSTRAINT \"${k.name}\" FOREIGN KEY (${quoted(k.columns)}) " +
                        "REFERENCES \"${k.referred}\" (${quoted(k.referredColumns)})"
                )
            }
        }
        log.info("Foreign keys deleting with the row referred to made refusing it: {}", keys.map { it.name })
    }

    /** A foreign key of the [table] on its [columns], referring to the [referredColumns] of the [referred] table. */
    private class Key(
        val name: String,
        val table: String,
        val columns: List<String>,
        val referred: String,
        val referredColumns: List<String>,
    )

    /** A foreign key [name] of the [table] found, referring to the [referred] table by its key [unique]. */
    private class Found(val name: String, val table: String, val unique: String, val referred: String)

    /** The foreign keys of the [TABLES] deleting with the row referred to, their columns in the order of the key. */
    private fun cascading(c: Connection): List<Key> {
        val found =
            c.prepareStatement(
                    """
                    SELECT rc.CONSTRAINT_NAME, tc.TABLE_NAME, rc.UNIQUE_CONSTRAINT_NAME, uc.TABLE_NAME
                    FROM INFORMATION_SCHEMA.REFERENTIAL_CONSTRAINTS rc
                    JOIN INFORMATION_SCHEMA.TABLE_CONSTRAINTS tc
                      ON tc.CONSTRAINT_SCHEMA = rc.CONSTRAINT_SCHEMA AND tc.CONSTRAINT_NAME = rc.CONSTRAINT_NAME
                    JOIN INFORMATION_SCHEMA.TABLE_CONSTRAINTS uc
                      ON uc.CONSTRAINT_SCHEMA = rc.UNIQUE_CONSTRAINT_SCHEMA
                     AND uc.CONSTRAINT_NAME = rc.UNIQUE_CONSTRAINT_NAME
                    WHERE rc.CONSTRAINT_SCHEMA = 'PUBLIC' AND rc.DELETE_RULE = 'CASCADE'
                    """
                        .trimIndent()
                )
                .use { s ->
                    s.executeQuery().use { r ->
                        buildList {
                            while (r.next()) add(Found(r.getString(1), r.getString(2), r.getString(3), r.getString(4)))
                        }
                    }
                }
                .filter { it.table in TABLES }
        return found.map { f ->
            val columns = columnsOf(c, f.name)
            val referredColumns = columnsOf(c, f.unique).map { it.first }
            // Each column of the key refers to the column of its place in the key referred to
            Key(f.name, f.table, columns.map { it.first }, f.referred, columns.map { referredColumns[it.second - 1] })
        }
    }

    /**
     * The columns of the constraint [name], in the order of the key, each with its place in the key it refers to (of a
     * key referring to none, its own).
     */
    private fun columnsOf(c: Connection, name: String): List<Pair<String, Int>> =
        c.prepareStatement(
                "SELECT COLUMN_NAME, COALESCE(POSITION_IN_UNIQUE_CONSTRAINT, ORDINAL_POSITION) " +
                    "FROM INFORMATION_SCHEMA.KEY_COLUMN_USAGE " +
                    "WHERE CONSTRAINT_SCHEMA = 'PUBLIC' AND CONSTRAINT_NAME = ? ORDER BY ORDINAL_POSITION"
            )
            .use { s ->
                s.setString(1, name)
                s.executeQuery().use { r -> buildList { while (r.next()) add(r.getString(1) to r.getInt(2)) } }
            }

    private fun quoted(columns: List<String>) = columns.joinToString { "\"$it\"" }

    private companion object {
        /** The tables of the universes and of the normalized fandoms whose keys are made refusing. */
        val TABLES =
            setOf(
                "UNIVERSE_CHARACTER",
                "UNIVERSE_CHARACTER_CLASS",
                "UNIVERSE_CHARACTER_PROPERTY",
                "UNIVERSE_CHARACTER_CHOICE",
                "UNIVERSE_CLASS_CHOICE",
                "UNIVERSE_PROPERTY",
                "FANDOM_ENTRY",
                "FANDOM_PARENT",
                "FANDOM_DISTINCT",
            )
    }
}
