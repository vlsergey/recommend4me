package db.dictionaries

import java.sql.DriverManager
import java.sql.Statement
import kotlin.test.Test
import kotlin.test.assertEquals

/** Give migrations predating V112 the table they actually ran on. */
internal fun legacyMarks(statement: Statement) {
    statement.execute("DROP TABLE IF EXISTS work_character_mark")
    statement.execute("DROP TABLE IF EXISTS character_mark_history")
    val original = migration("V71__answers_said_by_and_character_marks")
    statement.execute(original.substring(original.indexOf("CREATE TABLE work_character_mark")))
}

private fun migration(name: String) =
    CharacterTraitsTest::class.java.getResource("/db/dictionaries/$name.sql")!!.readText()

class CharacterTraitsTest {
    @Test
    fun `owner traits win and unrecognized legacy answers remain recoverable`() {
        DriverManager.getConnection("jdbc:h2:mem:").use { db ->
            db.createStatement().use { s ->
                s.execute("CREATE TABLE normalized_tag(id BIGINT PRIMARY KEY, name VARCHAR)")
                s.execute("CREATE TABLE tag_stat(tag BIGINT, calculated_name VARCHAR)")
                s.execute(
                    "CREATE TABLE work_facet_correction(work BIGINT, facet VARCHAR, value_key VARCHAR, " +
                        "PRIMARY KEY(work, facet, value_key))"
                )
                legacyMarks(s)
                s.execute("INSERT INTO work_facet_correction VALUES (1,'characters','42')")
                s.execute("INSERT INTO normalized_tag VALUES (1,'female'),(2,'male'),(3,NULL),(4,'unknown')")
                s.execute("INSERT INTO tag_stat VALUES (3,'Омега')")
                s.execute(
                    "INSERT INTO work_character_mark VALUES " +
                        "(1,'characters','42',1,NULL,NOW()), (1,'characters','42',2,'ai',NOW()), " +
                        "(1,'characters','42',3,'ai',NOW()), (1,'characters','42',4,NULL,NOW())"
                )
                s.execute(migration("V112__character_mark_codes"))
                s.executeQuery("SELECT mark_code, said_by FROM work_character_mark").use { rows ->
                    val actual = buildMap { while (rows.next()) put(rows.getString(1), rows.getString(2)) }
                    assertEquals(mapOf("female" to null, "omega" to "ai"), actual)
                }
                s.executeQuery("SELECT COUNT(*) FROM character_mark_history").use { rows ->
                    rows.next()
                    assertEquals(4, rows.getInt(1))
                }
            }
        }
    }
}
