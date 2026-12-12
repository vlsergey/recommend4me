package db.source

import io.github.vlsergey.recommend4me.database.Database
import io.github.vlsergey.recommend4me.part.PartStore
import io.github.vlsergey.recommend4me.suggestion.ValueNameRepository
import io.github.vlsergey.recommend4me.textvector.PhraseVectorRepository
import io.github.vlsergey.recommend4me.vector.Vectors
import java.nio.file.Files
import java.sql.Connection
import java.sql.DriverManager
import java.util.concurrent.locks.ReentrantLock
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.flywaydb.core.Flyway

/**
 * A source's file of the time the vectors of the short texts and of the values' names were kept in half precision,
 * migrated: every one kept a byte a number ([V55__phrase_vectors_in_int8], [V56__value_vectors_in_int8]), read as it
 * was within a step of its scale — of encoders whose last vectors are not the table's last.
 */
class ShortVectorsMigratedTest {

    @Test
    fun `the vectors of the phrases and of the values' names kept a byte a number`() {
        val folder = Files.createTempDirectory("short-int8")
        val file = folder.resolve("source")
        val url = "jdbc:h2:file:${file.toAbsolutePath().toString().replace('\\', '/')}"
        Flyway.configure().dataSource(url, "sa", "").locations("classpath:db/source").target("52").load().migrate()
        val random = Random(5)
        val (phrases, values) =
            DriverManager.getConnection(url, "sa", "").use { c -> phrases(c, random) to values(c, random) }
        PartStore(folder, whenAsked = false).use { store ->
            val dropped = V53__texts_not_encoded_dropped(store, emptySet())
            Database("test/source", file, "source", code = listOf(dropped)).use { db ->
                val phrasesRead = PhraseVectorRepository(db.dsl, ReentrantLock())
                listOf("big", "small").forEach { encoder ->
                    val written = phrases.filterKeys { it.second == encoder }.mapKeys { it.key.first }
                    val read = phrasesRead.phrases(phrases.keys.map { it.first }, encoder)
                    assertEquals(written.keys, read.keys)
                    written.forEach { (key, was) -> assertClose(was, read.getValue(key), "$key") }
                }
                val valuesRead = ValueNameRepository(db.dsl)
                values.forEach { (key, was) ->
                    val read = valuesRead.of(key.first, key.third, listOf(key.second)).getValue(key.second)
                    assertClose(was, read.second, "$key")
                }
                listOf("phrase_vector", "facet_value_vector").forEach { table ->
                    val lengths = db.dsl.fetch("SELECT encoder, OCTET_LENGTH(vec) FROM $table")
                    assertTrue(
                        lengths.all { it.get(1, Int::class.java) == (if (it.get(0) == "big") BIG else SMALL) + 2 },
                        "$table: $lengths",
                    )
                }
            }
        }
    }

    private fun vector(random: Random, encoder: String) =
        Vectors.unit(FloatArray(if (encoder == "big") BIG else SMALL) { random.nextFloat() - 0.5f })

    /** Vectors of short texts in half precision, the small encoder's last not the table's last. */
    private fun phrases(c: Connection, random: Random): Map<Pair<Long, String>, FloatArray> =
        listOf(1L to "big", 2L to "big", 3L to "small", 4L to "small", 5L to "big").associateWith { (key, encoder) ->
            vector(random, encoder).also { v ->
                c.prepareStatement("INSERT INTO phrase_vector (text_key, encoder, vec) VALUES (?, ?, ?)").use {
                    listOf(key, encoder, Vectors.half(v)).forEachIndexed { i, value -> it.setObject(i + 1, value) }
                    it.executeUpdate()
                }
            }
        }

    /** Vectors of values' names in half precision, of two facets, the small encoder's last not the table's last. */
    private fun values(c: Connection, random: Random): Map<Triple<String, String, String>, FloatArray> =
        listOf(
                Triple("characters", "a", "big"),
                Triple("characters", "b", "small"),
                Triple("characters", "c", "big"),
                Triple("tags", "x", "small"),
                Triple("tags", "y", "big"),
                Triple("tags", "z", "big"),
            )
            .associateWith { key ->
                vector(random, key.third).also { v ->
                    c.prepareStatement(
                            "INSERT INTO facet_value_vector (facet, value_key, encoder, name_hash, vec) " +
                                "VALUES (?, ?, ?, 'h', ?)"
                        )
                        .use {
                            listOf(key.first, key.second, key.third, Vectors.half(v)).forEachIndexed { i, value ->
                                it.setObject(i + 1, value)
                            }
                            it.executeUpdate()
                        }
                }
            }

    /** A step of its scale apart at most, and of half precision's own last digits. */
    private fun assertClose(was: FloatArray, now: FloatArray, what: String) {
        val step = was.maxOf { abs(it) } / INT8_STEPS
        assertTrue(was.size == now.size && was.indices.all { abs(was[it] - now[it]) <= step * TOLERANCE }, what)
    }

    private companion object {
        const val BIG = 16
        const val SMALL = 8
        const val INT8_STEPS = 127f

        /** A step of the scale, rounded to the nearest, and half precision's own rounding over it. */
        const val TOLERANCE = 0.51f
    }
}
