package db.source

import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.database.Database
import io.github.vlsergey.recommend4me.fulltext.FullTextCentre
import io.github.vlsergey.recommend4me.fulltext.FullTextVectors
import io.github.vlsergey.recommend4me.fulltext.SiteCentres
import io.github.vlsergey.recommend4me.fulltext.TextWindow
import io.github.vlsergey.recommend4me.part.PartStore
import io.github.vlsergey.recommend4me.vector.ByteVectors
import java.nio.ByteBuffer
import java.nio.file.Files
import java.sql.DriverManager
import java.util.Random
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.flywaydb.core.Flyway

/**
 * A source's file of the time the full-text vectors had no factor of a window and were made by a centre of the type,
 * migrated ([V86__full_text_vectors_factored]): a chapter's and a text's full-text vectors made by the site's centres
 * as the application makes them, of the vectors kept, with the characters they had; a chapter whose windows are not as
 * many as its full-text vectors had left of none; the rows told the centres' keys.
 */
class FullTextVectorsFactoredTest {
    private val draw = Random(3)

    private fun unit(): FloatArray {
        val v = FloatArray(DIM) { draw.nextGaussian().toFloat() }
        val n = sqrt(v.sumOf { it.toDouble() * it }).toFloat()
        return FloatArray(DIM) { v[it] / n }
    }

    /** Full-text vectors as kept before: of every window its characters and its bits, no factor. */
    private fun before(spans: List<Pair<Int, Int>>): ByteArray {
        val words = DIM / Long.SIZE_BITS
        val out = ByteBuffer.allocate(2 * Int.SIZE_BYTES + spans.size * (2 * Int.SIZE_BYTES + words * Long.SIZE_BYTES))
        out.putInt(words).putInt(spans.size)
        spans.forEach { (from, to) ->
            out.putInt(from).putInt(to)
            repeat(words) { out.putLong(draw.nextLong()) }
        }
        return out.array()
    }

    @Test
    fun `the full-text vectors made by the site's centres, every window with its factor`() {
        val folder = Files.createTempDirectory("full-text-factored")
        val file = folder.resolve("source")
        val url = "jdbc:h2:file:${file.toAbsolutePath().toString().replace('\\', '/')}"
        // The file as it was: migrated to V85, a work of two chapters and an annotation searched by meaning
        Flyway.configure().dataSource(url, "sa", "").locations("classpath:db/source").target("85").load().migrate()
        val site =
            SiteCentres(
                FullTextCentre("s:chapters:2026-12-16", FloatArray(DIM) { 0.05f }),
                mapOf("annotation" to FullTextCentre("s:annotation:2026-12-16", FloatArray(DIM) { -0.05f })),
            )
        val windows = List(3) { unit() }
        val spans = listOf(0 to 10, 8 to 20, 18 to 30)
        val annotation = unit()
        PartStore(folder, whenAsked = false).use { store ->
            val itemId = rows(url, annotation).toString()
            store.putWindows(itemId, "c1", windows)
            store.fullText.put(itemId, "c1", before(spans))
            // Of two windows now, its full-text vectors of three
            store.putWindows(itemId, "c2", windows.take(2))
            store.fullText.put(itemId, "c2", before(spans))
            store.fullText.put(itemId, "text:annotation", before(listOf(0 to 40)))

            Database(
                    "test/source",
                    file,
                    "source",
                    code = listOf(V86__full_text_vectors_factored(store, lazy { site }, HeldBackground())),
                )
                .use { db ->
                    val kept = store.fullText.of(itemId, listOf("c1", "c2", "text:annotation"))
                    val chapter =
                        FullTextVectors.pack(spans.zip(windows) { (f, t), v -> TextWindow(f, t, v) }, site.chapters)
                    assertContentEquals(chapter, kept["c1"], "the chapter's, as the application makes them")
                    assertNull(kept["c2"], "the chapter of fewer windows")
                    val text =
                        FullTextVectors.pack(listOf(TextWindow(0, 40, unpacked(annotation))), site.text("annotation"))
                    assertContentEquals(text, kept["text:annotation"], "the annotation's")
                    assertEquals(
                        listOf("c1" to "s:chapters:2026-12-16", "c2" to null),
                        db.dsl.fetch("SELECT part_id, full_text FROM part ORDER BY part_id").map {
                            it.get(0, String::class.java) to it.get(1, String::class.java)
                        },
                    )
                    assertEquals(
                        "s:annotation:2026-12-16",
                        db.dsl.fetchValue("SELECT full_text FROM text_vector"),
                    )
                }
        }
    }

    /**
     * The rows of the file at [url] as they were: a work, its two chapters' and its [annotation]'s full-text vectors
     * made by a centre of the type; the work's number.
     */
    private fun rows(url: String, annotation: FloatArray): Long =
        DriverManager.getConnection(url, "sa", "").use { c ->
            val id =
                c.createStatement().use { s ->
                    s.execute(
                        "INSERT INTO item (site_id, url, title, version, updated_at, first_seen_at) " +
                            "VALUES ('w1', 'u', 't', '', NOW(), NOW())"
                    )
                    s.executeQuery("SELECT internal_id FROM item").use {
                        it.next()
                        it.getLong(1)
                    }
                }
            c.createStatement().use { s ->
                listOf("c1", "c2").forEachIndexed { k, part ->
                    s.execute(
                        "INSERT INTO part (item_id, part_id, position, text_changed_at, full_text) " +
                            "VALUES ($id, '$part', $k, NOW(), 'mx8t1yku')"
                    )
                }
            }
            c.prepareStatement(
                    "INSERT INTO text_vector (item_id, text_key, encoder, text_hash, vec, full_text) " +
                        "VALUES (?, 'annotation', 'e', 'h', ?, 'mx8t1yku')"
                )
                .use {
                    it.setLong(1, id)
                    it.setBytes(2, ByteVectors.pack(annotation))
                    it.executeUpdate()
                }
            id
        }

    /** The vector as the database keeps it, a byte a number, read back. */
    private fun unpacked(v: FloatArray) = ByteVectors.unpack(ByteVectors.pack(v))

    private companion object {
        const val DIM = 64
    }
}
