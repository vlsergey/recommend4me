package io.github.vlsergey.recommend4me.manner

import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.part.PartStore
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import io.github.vlsergey.recommend4me.vector.Vectors
import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import java.sql.ResultSet
import java.util.Properties
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V51__work_word_tops_made::class.java)

/** A source a migration reads the texts of: its id, its file without its `.mv.db`, its folder of the store of texts. */
class SourceTexts(val id: String, val file: Path, val folder: Path)

/** A content type a migration makes the tops of: its id, its folder, its sources. */
class TypeTexts(val id: String, val folder: Path, val sources: List<SourceTexts>)

/** What a work's text is made of: the hash of its parts on the site, and the parts taken off it. */
private class TextMade(val hash: String, val takenOff: Set<String>)

/**
 * THE TOPS OF THE WORDS OF THE WORKS KEPT MADE (owner, 2026-12-01: "the table of the tops of the texts is to be filled
 * within the migration, its progress told in the log once a minute with the expected time of its end"): of every
 * content type [types], every work's text — its item the application shows it with first that has one — counted as the
 * stage of the manners counts it ([WorkManners]) and kept with the language of the work as the index of the list holds
 * it ([MannerTops]), every source's texts read in one pass along the keys of its store, the counts of the languages
 * with them; the type's tops told kept as this version keeps them, so that the stage does not make them all again.
 * Broken off, it goes on: a work whose top was made of the same text and language is not counted again. A migration of
 * the application's own code, given the files it reads, each opened by it and closed before the application opens it.
 */
@Suppress("ClassName")
class V51__work_word_tops_made(private val types: List<TypeTexts>) : BaseJavaMigration() {

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) = types.forEach { made(context.connection, it) }

    private fun made(c: Connection, type: TypeTexts) {
        val sources = type.sources.filter { Files.exists(Path.of("${it.file}.mv.db")) }
        val index = type.folder.resolve(LIST_INDEX)
        // Of no index of the list, no language of any work: the stage of the manners makes them all
        if (sources.isEmpty() || !Files.exists(index)) return
        val languages = languagesOf(index)
        val texts = HashMap<ItemKey, TextMade>()
        sources.forEach { s -> fileOf(s.file).use { texts(it, s.id, texts) } }
        val chosen = chosen(c, sources.map { it.id }, texts)
        log.info("{}: the tops of the words of {} works to be made", type.id, chosen.size)
        MannerTops(type.folder).use { tops ->
            val progress = LoggedProgress(log, "${type.id}: the tops of the words of the works", chosen.size.toLong())
            sources.forEach { s ->
                PartStore(s.folder).use { store ->
                    Pass(s.id, chosen, texts, languages, tops, progress).run(store)
                }
            }
            progress.ended()
            tops.markMade(MannerTops.WORKS)
        }
    }

    /** One pass over the texts of a source's store: every item chosen counted once all its parts are read. */
    private class Pass(
        val source: String,
        val chosen: Map<ItemKey, Long>,
        val texts: Map<ItemKey, TextMade>,
        val languages: Map<String, String>,
        val tops: MannerTops,
        val progress: LoggedProgress,
    ) {
        private var item: ItemKey? = null
        private val parts = ArrayList<String>()

        fun run(store: PartStore) {
            store.forEachText { id, part, bytes ->
                val key = ItemKey(source, id.toLong())
                if (key != item) {
                    flush()
                    item = key
                }
                if (key in chosen && part !in texts[key]?.takenOff.orEmpty()) parts += bytes.toString(Charsets.UTF_8)
            }
            flush()
        }

        private fun flush() {
            val key = item ?: return
            val work = chosen[key]
            val language = languages[key.toString()]
            val text = texts[key]
            if (work != null && language != null && text != null) {
                val made = TopMade(language, text.hash)
                if (tops.works.of(listOf(work))[work]?.made != made) {
                    val top = WordTop.of(parts)
                    tops.works.write(work, top?.let { made }, top)
                }
            }
            if (work != null) progress.advance()
            parts.clear()
        }
    }

    private companion object {
        /** The file of the index of the list in a content type's folder. */
        const val LIST_INDEX = "list.duckdb"

        /** The facet of the languages of the works, by its filter id. */
        const val LANGUAGES = "languages"

        /** The first language of every item the index of the list holds one of: item's key to it. */
        fun languagesOf(index: Path): Map<String, String> {
            val out = HashMap<String, String>()
            val readOnly = Properties().apply { setProperty("duckdb.read_only", "true") }
            DriverManager.getConnection("jdbc:duckdb:${index.toAbsolutePath()}", readOnly).use { c ->
                c.prepareStatement("SELECT item_key, value_key FROM item_value WHERE facet = ? AND pos = 0").use { s ->
                    s.setString(1, LANGUAGES)
                    s.executeQuery().use { rs -> while (rs.next()) out[rs.getString(1)] = rs.getString(2) }
                }
            }
            return out
        }

        /**
         * Of every item of the [source] that has a text on its site, the hash of its parts as the stage of the manners
         * makes it ([WorkManners.hashOf]) and the parts taken off it, into [out].
         */
        fun texts(c: Connection, source: String, out: MutableMap<ItemKey, TextMade>) {
            var item: Long? = null
            val own = ArrayList<String>()
            val off = HashSet<String>()
            fun flush() {
                item?.let {
                    if (own.isNotEmpty())
                        out[ItemKey(source, it)] = TextMade(Vectors.hash(own.joinToString("\n")), off.toSet())
                }
                own.clear()
                off.clear()
            }
            streamed(
                c,
                "SELECT item_id, part_id, content_hash, taken_off_at FROM part WHERE content_hash IS NOT NULL " +
                    "ORDER BY item_id, position",
            ) { rs ->
                val id = rs.getLong("item_id")
                if (id != item) {
                    flush()
                    item = id
                }
                val part = rs.getString("part_id")
                if (rs.getTimestamp("taken_off_at") == null) own += "$part:${rs.getString("content_hash")}"
                else off += part
            }
            flush()
        }

        /**
         * Of every work of the [sources], the item its text is counted of: the first, in the order the application
         * shows a work's items in, that has a text ([texts]) — item to work.
         */
        fun chosen(c: Connection, sources: List<String>, texts: Map<ItemKey, TextMade>): Map<ItemKey, Long> {
            val best = HashMap<Long, Pair<ItemKey, Shown>>()
            val among = sources.joinToString(",") { "'${it.replace("'", "''")}'" }
            streamed(
                c,
                "SELECT normalized, source, item, shown_first, fullness FROM site_work WHERE source IN ($among)",
            ) { rs ->
                val key = ItemKey(rs.getString(2), rs.getLong(3))
                if (key !in texts) return@streamed
                val shown = Shown(rs.getObject("shown_first") as Boolean?, rs.getObject("fullness") as Long?, key)
                val work = rs.getLong(1)
                if (best[work]?.second?.let { SHOWN.compare(shown, it) < 0 } != false) best[work] = key to shown
            }
            return best.entries.associate { (work, chosen) -> chosen.first to work }
        }

        /** How an item of a work is shown: first of a finished book, then the fullest, then by its key. */
        private class Shown(val first: Boolean?, val fullness: Long?, val key: ItemKey)

        /** The order a work's items are shown in ([io.github.vlsergey.recommend4me.work.WorkGroups]). */
        private val SHOWN: Comparator<Shown> =
            compareBy<Shown, Boolean?>(nullsLast(reverseOrder())) { it.first }
                .thenBy(nullsLast(reverseOrder())) { it.fullness }
                .thenBy { it.key.source }
                .thenBy { it.key.id }

        /** A connection of its own to the H2 file [file] — without its `.mv.db` —, the caller's to close. */
        fun fileOf(file: Path): Connection =
            DriverManager.getConnection(
                "jdbc:h2:file:${file.toAbsolutePath().toString().replace('\\', '/')};DB_CLOSE_ON_EXIT=FALSE",
                "sa",
                "",
            )

        /** Every row of the [sql] of the connection [c], one at a time. */
        fun streamed(c: Connection, sql: String, row: (ResultSet) -> Unit) =
            c.createStatement().use { s -> s.executeQuery(sql).use { rs -> while (rs.next()) row(rs) } }
    }
}
