package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.database.Database
import java.nio.file.Files
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import org.flywaydb.core.Flyway

/**
 * The key of a value's name ([NameKey]): in lower case, its punctuation spaces, its spaces single, none at its ends;
 * every value named before it kept given it by the migration (V46-V48), a value named after it given it as it is named,
 * and the values named alike found by it.
 */
class NameKeysTest {
    @Test
    fun `a name's key`() {
        assertEquals("магия", NameKey.of(" Магия "))
        assertEquals("гарри поттер", NameKey.of("Гарри   Поттер."))
        assertEquals("harry potter philosopher s stone", NameKey.of("Harry Potter: Philosopher's Stone!"))
        assertEquals("", NameKey.of(" ... "))
    }

    @Test
    fun `the names kept before are keyed by the migration, a name written after as it is written`() {
        val file = Files.createTempDirectory("name-keys").resolve("source")
        val url = "jdbc:h2:file:${file.toAbsolutePath().toString().replace('\\', '/')}"
        Flyway.configure().dataSource(url, "sa", "").locations("classpath:db/source").target("45").load().migrate()
        DriverManager.getConnection(url, "sa", "").use { c ->
            c.createStatement().use { s ->
                s.execute(
                    "INSERT INTO facet_value (facet, value_key, name) VALUES " +
                        "('tags', '1', 'Магия'), ('tags', '2', ' магия.'), ('fandoms', '3', 'Гарри Поттер')"
                )
            }
        }
        Database("test/source", file, "source", listOf("classpath:db/test-sites")).use { db ->
            val keys =
                db.dsl.fetch("SELECT value_key, name_key FROM facet_value").associate { r ->
                    r.get(0, String::class.java) to r.get(1, String::class.java)
                }
            assertEquals(mapOf("1" to "магия", "2" to "магия", "3" to "гарри поттер"), keys)

            val dictionary = FacetDictionaryRepository(db.dsl)
            dictionary.nameFacetValues("tags", mapOf("4" to "МАГИЯ!"))
            assertEquals(
                mapOf("магия" to setOf("1", "2", "4")),
                dictionary.keysNamedAlike("tags", listOf("магия")).mapValues { it.value.toSet() },
            )
            assertEquals(emptyMap(), dictionary.keysNamedAlike("fandoms", listOf("магия")))
        }
    }
}
