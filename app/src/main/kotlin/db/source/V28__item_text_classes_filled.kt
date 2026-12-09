package db.source

import io.github.vlsergey.recommend4me.part.CharClasses
import io.github.vlsergey.recommend4me.part.PartStore
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import io.github.vlsergey.recommend4me.text.TextForm
import java.sql.Connection
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V28__item_text_classes_filled::class.java)

/**
 * THE CHARACTERS OF THE TEXTS KEPT BEFORE BY THEIR CLASSES (V27): the text of every part whose text is kept read of the
 * [store], an item's parts together, in the order of the items, their classes summed ([CharClasses]) and written to the
 * item a portion at a time, each kept as it is done, how far told in the log. A migration of the application's own
 * code, given the store it reads ([io.github.vlsergey.recommend4me.database.Database]).
 */
@Suppress("ClassName")
class V28__item_text_classes_filled(private val store: PartStore) : BaseJavaMigration() {

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) {
        val c = context.connection
        val autoCommit = c.autoCommit
        c.autoCommit = false
        try {
            val kept = keptParts(c)
            // A long start followed in the log: the file locked by the migration, nothing else tells
            val progress = LoggedProgress(log, "items whose texts' characters are classed", kept.size.toLong())
            var bytes = 0L
            kept.entries.chunked(PORTION).forEach { portion ->
                written(
                    c,
                    portion.map { (item, parts) ->
                        val sum = IntArray(CharClasses.NAMES.size)
                        store.texts(item, parts, TextForm.ORIGINAL).values.forEach { text ->
                            val own = text.toByteArray(Charsets.UTF_8)
                            val classes = CharClasses.of(own)
                            for (k in sum.indices) sum[k] += classes[k]
                            bytes += own.size
                        }
                        item to sum
                    },
                )
                progress.advance(portion.size.toLong())
            }
            progress.ended()
            log.info("the classes of the characters of {} items' texts ({} MB) written", kept.size, bytes / MEGABYTE)
        } finally {
            c.autoCommit = autoCommit
        }
    }

    /** The parts whose text is kept, by item, in the order of the items. */
    private fun keptParts(c: Connection): Map<String, List<String>> {
        val out = LinkedHashMap<String, MutableList<String>>()
        c.createStatement().use { s ->
            s.fetchSize = STREAMED
            s.executeQuery("SELECT item_id, part_id FROM part WHERE content_hash IS NOT NULL ORDER BY item_id, part_id")
                .use { r -> while (r.next()) out.getOrPut(r.getString(1)) { ArrayList() } += r.getString(2) }
        }
        return out
    }

    /** The classes of the items of [portion] written, and kept. */
    private fun written(c: Connection, portion: List<Pair<String, IntArray>>) {
        if (portion.isEmpty()) return
        c.prepareStatement(
                "UPDATE item SET text_letters_1 = ?, text_letters_2 = ?, text_letters_3 = ?, text_punctuation_1 = ?, " +
                    "text_punctuation_2 = ?, text_spaces = ?, text_breaks = ?, text_other = ? WHERE item_id = ?"
            )
            .use { u ->
                portion.forEach { (id, classes) ->
                    classes.forEachIndexed { k, v -> u.setInt(k + 1, v) }
                    u.setString(classes.size + 1, id)
                    u.addBatch()
                }
                u.executeBatch()
            }
        c.commit()
    }

    private companion object {
        /** The items written and committed at a time. */
        const val PORTION = 5000

        /** The rows of the parts read at a time. */
        const val STREAMED = 10_000

        const val MEGABYTE = 1 shl 20
    }
}
