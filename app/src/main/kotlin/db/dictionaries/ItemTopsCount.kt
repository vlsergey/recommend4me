package db.dictionaries

import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.manner.MannerTops
import io.github.vlsergey.recommend4me.manner.TopMade
import io.github.vlsergey.recommend4me.manner.WordTop
import io.github.vlsergey.recommend4me.part.PartStore
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import io.github.vlsergey.recommend4me.text.TextForm
import io.github.vlsergey.recommend4me.vector.Vectors
import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import java.sql.ResultSet
import java.util.Properties
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(ItemTopsCount::class.java)

/** A source a migration reads the texts of: its id, its file without its `.mv.db`, its folder of the store of texts. */
class SourceTexts(val id: String, val file: Path, val folder: Path)

/** A content type a migration makes the tops of: its id, its folder, its sources. */
class TypeTexts(val id: String, val folder: Path, val sources: List<SourceTexts>)

/** What an item's text is made of: the hash of its parts on the site, and its parts not taken off, in their order. */
private class TextMade(val hash: String, val parts: List<String>)

/**
 * THE TOPS OF THE WORDS OF THE SITES' ITEMS COUNTED OF THE TEXTS OF THEIR SOURCES' STORES, what a migration counts
 * ([V68__item_word_tops_made]): of a content type, every item's own text counted as the stage of the manners counts it
 * ([io.github.vlsergey.recommend4me.manner.WorkManners]) and kept with the language of its work as the index of the
 * list holds it — none of one not known yet ([MannerTops]) —, the texts of every source's items read of its store in
 * the order of its keys, the counts of the languages with them; an item whose top was made of the same text and
 * language not counted again — broken off, it goes on where it was. Every file opened by it and closed before the
 * application opens it; its progress told in the log once a minute ([LoggedProgress]).
 */
internal object ItemTopsCount {

    /** The tops of the items of the [type] counted; then [after] with the tops. */
    fun count(type: TypeTexts, after: (MannerTops) -> Unit) {
        val sources = type.sources.filter { Files.exists(Path.of("${it.file}.mv.db")) }
        val index = type.folder.resolve(LIST_INDEX)
        // Of no index of the list, no language of any item: the stage of the manners makes them all
        if (sources.isEmpty() || !Files.exists(index)) return
        val languages = languagesOf(index)
        val texts = HashMap<ItemKey, TextMade>()
        sources.forEach { s -> fileOf(s.file).use { texts(it, s.id, texts) } }
        val counted = texts.keys.toList()
        log.info("{}: the tops of the words of {} items to be made", type.id, counted.size)
        MannerTops(type.folder).use { tops ->
            val progress = LoggedProgress(log, "${type.id}: the tops of the words of the items", counted.size.toLong())
            sources.forEach { s ->
                PartStore(s.folder).use { store ->
                    counted
                        .filter { it.source == s.id }
                        .sortedBy { it.id.toString() }
                        .forEach { key ->
                            counted(store, key, texts.getValue(key), languages[key.toString()], tops)
                            progress.advance()
                        }
                }
            }
            progress.ended()
            after(tops)
        }
    }

    /** The top of the item [key] counted of its texts in the [store], unless it was made of the same already. */
    private fun counted(store: PartStore, key: ItemKey, text: TextMade, language: String?, tops: MannerTops) {
        val made = TopMade(language, text.hash)
        if (tops.items.of(listOf(key))[key]?.made == made) return
        val read = store.texts(key.id.toString(), text.parts, TextForm.ORIGINAL)
        val top = WordTop.of(text.parts.mapNotNull { read[it] })
        tops.items.write(key, top?.let { made }, top)
    }

    /** The file of the index of the list in a content type's folder. */
    private const val LIST_INDEX = "list.duckdb"

    /** The facet of the languages of the works, by its filter id. */
    private const val LANGUAGES = "languages"

    /** The first language of every item the index of the list holds one of: item's key to it. */
    private fun languagesOf(index: Path): Map<String, String> {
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
     * makes it ([io.github.vlsergey.recommend4me.manner.WorkManners.hashOf]) and its parts not taken off, into [out].
     */
    private fun texts(c: Connection, source: String, out: MutableMap<ItemKey, TextMade>) {
        var item: Long? = null
        val own = ArrayList<String>()
        val parts = ArrayList<String>()
        fun flush() {
            item?.let {
                if (own.isNotEmpty())
                    out[ItemKey(source, it)] = TextMade(Vectors.hash(own.joinToString("\n")), parts.toList())
            }
            own.clear()
            parts.clear()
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
            if (rs.getTimestamp("taken_off_at") == null) {
                own += "$part:${rs.getString("content_hash")}"
                parts += part
            }
        }
        flush()
    }

    /** A connection of its own to the H2 file [file] — without its `.mv.db` —, the caller's to close. */
    private fun fileOf(file: Path): Connection =
        DriverManager.getConnection(
            "jdbc:h2:file:${file.toAbsolutePath().toString().replace('\\', '/')};DB_CLOSE_ON_EXIT=FALSE",
            "sa",
            "",
        )

    /** Every row of the [sql] of the connection [c], one at a time. */
    private fun streamed(c: Connection, sql: String, row: (ResultSet) -> Unit) =
        c.createStatement().use { s -> s.executeQuery(sql).use { rs -> while (rs.next()) row(rs) } }
}
