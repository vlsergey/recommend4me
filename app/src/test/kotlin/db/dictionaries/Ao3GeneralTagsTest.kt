package db.dictionaries

import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class Ao3GeneralTagsTest {
    @Test
    fun `only the site marker is removed and the dictionary is dated only on change`() {
        val sql = javaClass.getResource("/db/dictionaries/V115__ao3_general_tags.sql")!!.readText()
        DriverManager.getConnection("jdbc:h2:mem:").use { db ->
            db.createStatement().use { s ->
                s.execute("CREATE TABLE site_tag_fandom(source VARCHAR, tag VARCHAR, fandom VARCHAR)")
                s.execute(
                    "CREATE TABLE dictionary_date(dictionary VARCHAR PRIMARY KEY, " +
                        "changed_at TIMESTAMP WITH TIME ZONE)"
                )
                s.execute(
                    "INSERT INTO site_tag_fandom VALUES ('ao3', 'au', 'No Fandom'), " +
                        "('ao3', 'alternate universe', 'no fandom'), ('ao3', 'alternate universe', 'Original Work'), " +
                        "('other', 'au', 'No Fandom')"
                )
                s.execute(sql)
                s.executeQuery("SELECT source, fandom FROM site_tag_fandom ORDER BY source").use { rows ->
                    assertEquals(
                        listOf("ao3:Original Work", "other:No Fandom"),
                        buildList { while (rows.next()) add("${rows.getString(1)}:${rows.getString(2)}") },
                    )
                }
                s.executeQuery("SELECT changed_at FROM dictionary_date WHERE dictionary = 'tags:books'").use { rows ->
                    assertTrue(rows.next() && rows.getTimestamp(1) != null)
                }
                s.execute("DELETE FROM dictionary_date")
                s.execute(sql)
                s.executeQuery("SELECT COUNT(*) FROM dictionary_date").use { rows ->
                    rows.next()
                    assertEquals(0, rows.getInt(1))
                }
            }
        }
    }
}
