package db.source

import io.github.vlsergey.recommend4me.background.Background
import io.github.vlsergey.recommend4me.fulltext.FullTextCentre
import io.github.vlsergey.recommend4me.fulltext.SiteCentres
import io.github.vlsergey.recommend4me.part.PartStore
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import io.github.vlsergey.recommend4me.vector.ByteVectors
import java.nio.ByteBuffer
import java.sql.Connection
import java.util.Random
import jdk.incubator.vector.FloatVector
import jdk.incubator.vector.VectorOperators
import kotlin.math.abs
import kotlin.math.sqrt
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V86__full_text_vectors_factored::class.java)

/**
 * THE FULL-TEXT VECTORS MADE BY THE SITE'S CENTRES, EVERY WINDOW WITH ITS OWN FACTOR (owner, 2026-12-16: the centres of
 * a site come with a version of the application, "exactly what the migrations are for"): of every chapter, of the
 * vectors of its windows kept, and of every text searched by meaning, of its vector kept, the full-text vectors made
 * anew — less the centre of the site's chapters or of that text ([centres], of the configuration of the site's plugin),
 * turned by the rotation, a bit a number, and the window's factor in half precision before its bits — each with the
 * characters its windows had; the rows told the centre's key. No model runs; a chapter whose windows are not as many as
 * its full-text vectors had is left of none, told in the log. A pass over the store in the order of its keys, an item
 * at a time, the chapters of a few hundred items side by side ([Background.sideBySide]), how far told in the log; done
 * again from its start if broken off, it makes the same.
 *
 * The rotation and the making of the bits are copied of the application's (`fulltext.FullTextCentre`,
 * `fulltext.FullTextVectors`), as they were as it was written.
 */
@Suppress("ClassName")
class V86__full_text_vectors_factored(
    private val parts: PartStore,
    private val centres: Lazy<SiteCentres>,
    private val background: Background,
) : BaseJavaMigration() {

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) {
        val c = context.connection
        val total = count(c, "SELECT COUNT(*) FROM part WHERE full_text IS NOT NULL")
        val texts = count(c, "SELECT COUNT(*) FROM text_vector WHERE full_text IS NOT NULL")
        if (total == 0L && texts == 0L) return
        val site = centres.value
        val progress = LoggedProgress(log, "the full-text vectors made by the site's centres", total + texts)
        val items = LinkedHashMap<String, MutableList<Pair<String, ByteArray>>>()
        val left = ArrayList<Pair<String, String>>()
        parts.fullText.forEach { itemId, partId, bytes ->
            if (itemId !in items && items.size >= ITEMS) {
                left += made(items, site.chapters, progress)
                items.clear()
            }
            if (!partId.startsWith(TEXT)) items.getOrPut(itemId) { ArrayList() } += partId to bytes
        }
        left += made(items, site.chapters, progress)
        val ofTexts = texts(c, site, progress)
        keyed(c, site, left)
        progress.ended()
        log.info(
            "The full-text vectors made by the site's centres: {} chapters, {} of them left of none, {} texts",
            total,
            left.size,
            ofTexts,
        )
    }

    /**
     * The chapters kept of the [items] made anew by the [centre] of their windows, the items side by side; those whose
     * windows are not as many as their full-text vectors had, gone: the item and part of each.
     */
    private fun made(
        items: Map<String, List<Pair<String, ByteArray>>>,
        centre: FullTextCentre,
        progress: LoggedProgress,
    ): List<Pair<String, String>> {
        val made =
            background.sideBySide(
                "full-text-vectors-factored",
                THREADS,
                items.map { (itemId, kept) ->
                    {
                        val windows = parts.windows(itemId, kept.map { it.first })
                        kept.map { (partId, bytes) ->
                            val spans = spansOf(bytes)
                            val vectors = windows[partId]
                            val packed =
                                if (spans != null && vectors != null && vectors.size == spans.size)
                                    pack(spans, vectors, centre)
                                else null
                            Triple(itemId, partId, packed)
                        }
                    }
                },
            )
        val left = ArrayList<Pair<String, String>>()
        made.flatten().forEach { (itemId, partId, packed) ->
            if (packed != null) parts.fullText.put(itemId, partId, packed)
            else {
                parts.fullText.delete(itemId, partId)
                left += itemId to partId
            }
            progress.advance()
        }
        return left
    }

    /** Every text searched by meaning made anew of its vector kept, by the centre of its text; how many. */
    private fun texts(c: Connection, site: SiteCentres, progress: LoggedProgress): Long {
        var made = 0L
        c.createStatement().use { s ->
            s.fetchSize = STREAMED
            s.executeQuery("SELECT item_id, text_key, vec FROM text_vector WHERE full_text IS NOT NULL").use { r ->
                while (r.next()) {
                    val itemId = r.getLong(1).toString()
                    val key = TEXT + r.getString(2)
                    val kept = parts.fullText.of(itemId, listOf(key))[key]
                    val spans = kept?.let(::spansOf)
                    if (spans != null && spans.size == 1) {
                        val vector = ByteVectors.unpack(r.getBytes(3))
                        parts.fullText.put(itemId, key, pack(spans, listOf(vector), site.text(r.getString(2))))
                        made++
                    }
                    progress.advance()
                }
            }
        }
        return made
    }

    /**
     * The rows told the keys of the centres their full-text vectors are made by now; the chapters [left] of none told
     * of none.
     */
    private fun keyed(c: Connection, site: SiteCentres, left: List<Pair<String, String>>) {
        val autoCommit = c.autoCommit
        c.autoCommit = false
        try {
            c.prepareStatement("UPDATE part SET full_text = ? WHERE full_text IS NOT NULL").use {
                it.setString(1, site.chapters.key)
                it.executeUpdate()
            }
            c.prepareStatement("UPDATE part SET full_text = NULL WHERE item_id = ? AND part_id = ?").use { q ->
                left.forEach { (itemId, partId) ->
                    q.setLong(1, itemId.toLong())
                    q.setString(2, partId)
                    q.executeUpdate()
                }
            }
            c.commit()
            val keys =
                c.createStatement().use { s ->
                    s.executeQuery("SELECT DISTINCT text_key FROM text_vector WHERE full_text IS NOT NULL").use { r ->
                        generateSequence { if (r.next()) r.getString(1) else null }.toList()
                    }
                }
            keys.forEach { key ->
                c.prepareStatement("UPDATE text_vector SET full_text = ? WHERE text_key = ? AND full_text IS NOT NULL")
                    .use {
                        it.setString(1, site.text(key).key)
                        it.setString(2, key)
                        it.executeUpdate()
                    }
                c.commit()
            }
        } finally {
            c.autoCommit = autoCommit
        }
    }

    private fun count(c: Connection, sql: String): Long =
        c.createStatement().use { s -> s.executeQuery(sql).use { r -> if (r.next()) r.getLong(1) else 0L } }

    private companion object {
        /** The key of a text's full-text vectors in the store, before the text's key. */
        const val TEXT = "text:"

        /** The items whose chapters are made side by side, and on how many threads. */
        const val ITEMS = 256
        const val THREADS = 16

        /** The rows streamed from the database at a time: memory, not meaning. */
        const val STREAMED = 1000

        /** The bytes before the windows: a window's words of bits, how many windows. */
        const val HEAD = 2 * Int.SIZE_BYTES

        /** The bytes of a window before its bits, as kept before: its characters from and until. */
        const val BEFORE = 2 * Int.SIZE_BYTES

        /** The bytes of a window before its bits, as kept now: its characters from and until, its factor. */
        const val NOW = BEFORE + Short.SIZE_BYTES

        /** The seed every rotation is drawn of (`fulltext.FullTextRotation`). */
        const val SEED = 20_261_216L

        private val LANES = FloatVector.SPECIES_PREFERRED

        private val rotations = java.util.concurrent.ConcurrentHashMap<Int, Array<FloatArray>>()

        /**
         * The characters of every window of the full-text vectors [packed], kept as before or as now; none of a value
         * of neither.
         */
        fun spansOf(packed: ByteArray): List<Pair<Int, Int>>? {
            if (packed.size < HEAD) return null
            val b = ByteBuffer.wrap(packed)
            val words = b.getInt(0)
            val count = b.getInt(Int.SIZE_BYTES)
            val head = listOf(BEFORE, NOW).firstOrNull { packed.size == HEAD + count * (it + words * Long.SIZE_BYTES) }
            return head?.let {
                List(count) { k ->
                    val at = HEAD + k * (head + words * Long.SIZE_BYTES)
                    b.getInt(at) to b.getInt(at + Int.SIZE_BYTES)
                }
            }
        }

        /** The full-text vectors of the windows of [vectors] at the [spans], by the [centre], as kept now. */
        fun pack(spans: List<Pair<Int, Int>>, vectors: List<FloatArray>, centre: FullTextCentre): ByteArray {
            val words = (vectors.first().size + Long.SIZE_BITS - 1) / Long.SIZE_BITS
            val out = ByteBuffer.allocate(HEAD + spans.size * (NOW + words * Long.SIZE_BYTES))
            out.putInt(words).putInt(spans.size)
            spans.zip(vectors).forEach { (span, v) ->
                val turned = turned(v, centre.centre)
                var squares = 0f
                var sizes = 0f
                for (x in turned) {
                    squares += x * x
                    sizes += abs(x)
                }
                val factor = if (sizes > 0f) squares / sizes else 0f
                out.putInt(span.first).putInt(span.second).putShort(java.lang.Float.floatToFloat16(factor))
                val bits = LongArray(words)
                for (i in turned.indices) if (turned[i] > 0)
                    bits[i / Long.SIZE_BITS] = bits[i / Long.SIZE_BITS] or (1L shl (i % Long.SIZE_BITS))
                bits.forEach(out::putLong)
            }
            return out.array()
        }

        /** The vector [v] less the [centre], turned by the rotation of its size. */
        fun turned(v: FloatArray, centre: FloatArray?): FloatArray {
            val less = centre?.let { c -> FloatArray(v.size) { v[it] - c[it] } } ?: v
            val rotation = rotations.computeIfAbsent(v.size, ::rotation)
            val bound = LANES.loopBound(less.size)
            return FloatArray(rotation.size) { k ->
                val row = rotation[k]
                var sums = FloatVector.zero(LANES)
                var i = 0
                while (i < bound) {
                    sums = FloatVector.fromArray(LANES, row, i).fma(FloatVector.fromArray(LANES, less, i), sums)
                    i += LANES.length()
                }
                var s = sums.reduceLanes(VectorOperators.ADD)
                while (i < less.size) {
                    s += row[i] * less[i]
                    i++
                }
                s
            }
        }

        /** The random orthogonal matrix of [d] rows drawn of the [SEED]: rows of a normal law made orthonormal. */
        fun rotation(d: Int): Array<FloatArray> {
            val draw = Random(SEED)
            val rows = ArrayList<DoubleArray>()
            repeat(d) {
                val v = DoubleArray(d) { draw.nextGaussian() }
                rows.forEach { r ->
                    val p = (0 until d).sumOf { v[it] * r[it] }
                    for (i in 0 until d) v[i] -= p * r[i]
                }
                val n = sqrt(v.sumOf { it * it })
                rows += DoubleArray(d) { v[it] / n }
            }
            return Array(d) { k -> FloatArray(d) { rows[k][it].toFloat() } }
        }
    }
}
