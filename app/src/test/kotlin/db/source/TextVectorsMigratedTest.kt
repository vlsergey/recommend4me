package db.source

import io.github.vlsergey.recommend4me.database.Database
import io.github.vlsergey.recommend4me.part.PartStore
import io.github.vlsergey.recommend4me.part.PieceRepository
import io.github.vlsergey.recommend4me.textvector.TextVectorRepository
import io.github.vlsergey.recommend4me.vector.Vectors
import java.nio.file.Files
import java.sql.Connection
import java.sql.DriverManager
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.flywaydb.core.Flyway

/**
 * A source's file of the time the site's line of pairings had vectors and every vector was kept in half precision,
 * migrated: the vectors of the texts the source encodes no more gone with their pieces and full-text vectors
 * ([V53__texts_not_encoded_dropped]), the others kept a byte a number, read as they were within a step of their scale
 * ([V54__text_vectors_in_int8]) — of an encoder whose last item is not the file's last too.
 */
class TextVectorsMigratedTest {

    @Test
    fun `the texts encoded no more dropped, the rest kept a byte a number`() {
        val folder = Files.createTempDirectory("text-int8")
        val file = folder.resolve("source")
        val url = "jdbc:h2:file:${file.toAbsolutePath().toString().replace('\\', '/')}"
        Flyway.configure().dataSource(url, "sa", "").locations("classpath:db/source").target("52").load().migrate()
        val random = Random(4)
        val written = HashMap<Triple<Long, String, String>, FloatArray>()
        val ids =
            DriverManager.getConnection(url, "sa", "").use { c ->
                val ids = (1..3).map { item(c, "w$it") }
                fun vector(item: Long, key: String, encoder: String, size: Int) {
                    val v = Vectors.unit(FloatArray(size) { random.nextFloat() - 0.5f })
                    written[Triple(item, key, encoder)] = v
                    c.prepareStatement(
                            "INSERT INTO text_vector (item_id, text_key, encoder, text_hash, vec) " +
                                "VALUES (?, ?, ?, 'h', ?)"
                        )
                        .use {
                            it.setLong(1, item)
                            it.setString(2, key)
                            it.setString(3, encoder)
                            it.setBytes(4, Vectors.half(v))
                            it.executeUpdate()
                        }
                }
                ids.forEach { id ->
                    vector(id, "title", "big", BIG)
                    vector(id, "annotation", "big", BIG)
                    vector(id, "pairingsLine", "big", BIG)
                }
                // Another encoder's vectors of the first two items alone: its last item is not the file's
                ids.take(2).forEach { id -> vector(id, "notes", "small", SMALL) }
                ids
            }
        PartStore(folder, whenAsked = false).use { store ->
            ids.forEach { id ->
                store.pieces.put(id.toString(), PieceRepository.textKey("pairingsLine"), byteArrayOf(1))
                store.pieces.put(id.toString(), PieceRepository.textKey("annotation"), byteArrayOf(2))
            }
            val dropped = V53__texts_not_encoded_dropped(store, setOf("title", "annotation", "notes"))
            Database("test/source", file, "source", code = listOf(dropped)).use { db ->
                val vectors = TextVectorRepository(db.dsl)
                listOf("big" to BIG, "small" to SMALL).forEach { (encoder, size) ->
                    val read = vectors.ofMany(ids, encoder)
                    val expected = written.keys.filter { it.third == encoder && it.second != "pairingsLine" }
                    assertEquals(
                        expected.map { it.first to it.second }.toSet(),
                        read.flatMap { (id, own) -> own.keys.map { id to it } }.toSet(),
                    )
                    expected.forEach { k ->
                        val was = written.getValue(k)
                        val now = read.getValue(k.first).getValue(k.second)
                        // A step of its scale apart at most, and of half precision's own last digits
                        val step = was.maxOf { abs(it) } / INT8_STEPS
                        assertTrue(was.indices.all { abs(was[it] - now[it]) <= step * TOLERANCE }, "$k")
                    }
                }
                val lengths = db.dsl.fetch("SELECT encoder, OCTET_LENGTH(vec) FROM text_vector")
                assertTrue(
                    lengths.all { it.get(1, Int::class.java) == (if (it.get(0) == "big") BIG else SMALL) + 2 },
                    "$lengths",
                )
            }
            ids.forEach { id ->
                val left = store.pieces.of(id.toString(), listOf("text:pairingsLine", "text:annotation"))
                assertEquals(setOf("text:annotation"), left.keys)
            }
        }
    }

    private fun item(c: Connection, site: String): Long {
        c.createStatement().use {
            it.execute(
                "INSERT INTO item (site_id, url, title, version, updated_at, first_seen_at) " +
                    "VALUES ('$site', 'u', 't', '', NOW(), NOW())"
            )
            return it.executeQuery("SELECT internal_id FROM item WHERE site_id = '$site'").use { r ->
                r.next()
                r.getLong(1)
            }
        }
    }

    private companion object {
        const val BIG = 16
        const val SMALL = 8
        const val INT8_STEPS = 127f

        /** A step of the scale, rounded to the nearest, and half precision's own rounding over it. */
        const val TOLERANCE = 0.51f
    }
}
