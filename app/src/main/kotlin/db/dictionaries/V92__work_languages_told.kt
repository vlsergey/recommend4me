package db.dictionaries

import io.github.vlsergey.recommend4me.language.TextLanguage
import io.github.vlsergey.recommend4me.part.PartStore
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import io.github.vlsergey.recommend4me.text.TextForm
import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.Timestamp
import java.time.Instant
import java.util.Properties
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V92__work_languages_told::class.java)

/**
 * A source a migration tells the languages of the works of: its id, its file without its `.mv.db`, its folder of the
 * store of texts, the columns of its items' own texts, the field the language of its works' texts is in — its key and
 * the id the index of the list holds its values by — and the folder of its content type, of its index of the list.
 */
class LanguageSourceFile(
    val id: String,
    val file: Path,
    val folder: Path,
    val textColumns: List<String>,
    val field: String,
    val filterId: String,
    val typeFolder: Path,
) {
    /** The file of the index of the list of the source's content type. */
    val listIndex: Path
        get() = typeFolder.resolve(LIST_INDEX)

    private companion object {
        const val LIST_INDEX = "list.duckdb"
    }
}

/**
 * THE LANGUAGE OF EVERY WORK WRITTEN BEFORE THE APPLICATION TOLD IT, TOLD (owner, 2026-12-11: "for the existing ones,
 * fill it in a migration — for whom the current indexing does not fill it"): the application tells a work's language of
 * its texts as they are written ([io.github.vlsergey.recommend4me.language.WorkLanguages]); of every item of the
 * [sources] whose work has no answer on the field of the language yet — neither the owner's nor an agent's, the
 * search's telling of it before among them —, its own texts and its chapters read in their order till their language is
 * sure ([TextLanguage]) and, where the work's list shows another, answered on as an agent answers, the work dated as
 * its answers changed so that what follows of them is done. The answers the search's plugin gave before, by its own
 * name, are the application's teller's now. Every source read a thousand items at a time, the items of a portion told
 * side by side on threads of the migration's own — the application's threads
 * ([io.github.vlsergey.recommend4me.background .Background]) are not there yet as the databases are opened —, every
 * portion kept as it is done; broken off, it goes on: a work answered on is not read again. A migration of the
 * application's own code, given the files it reads, each opened by it and closed before the application opens it.
 */
@Suppress("ClassName")
class V92__work_languages_told(private val sources: List<LanguageSourceFile>) : BaseJavaMigration() {

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) {
        val c = context.connection
        c.prepareStatement("UPDATE work_facet_correction SET said_by = ? WHERE said_by = ?").use {
            it.setString(1, TextLanguage.TELLER)
            it.setString(2, SEARCH_TELLER)
            it.executeUpdate()
        }
        val pool = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors())
        try {
            sources.filter { Files.exists(Path.of("${it.file}.mv.db")) }.forEach { told(c, it, pool) }
        } finally {
            pool.shutdown()
        }
    }

    /** Of the source [s], the works answered on by their texts' language where their list shows another. */
    private fun told(c: Connection, s: LanguageSourceFile, pool: ExecutorService) {
        val workOf = HashMap<Long, Long>()
        streamed(c, "SELECT item, normalized FROM site_work WHERE source = ?", s.id) {
            workOf[it.getLong(1)] = it.getLong(2)
        }
        // A work of an answer on the field already: the owner's word, or one told before
        val answered = HashSet<Long>()
        streamed(c, "SELECT DISTINCT work FROM work_facet_correction WHERE facet = ?", s.field) {
            answered += it.getLong(1)
        }
        val shown = if (Files.exists(s.listIndex)) shownOf(s) else emptyMap()
        fileOf(s.file).use { file ->
            val chapters = chaptersOf(file)
            val columns = columnsOf(file, s.textColumns)
            val progress = LoggedProgress(log, "${s.id}: the languages of the works told", workOf.size.toLong())
            PartStore(s.folder).use { store ->
                val portion = ArrayList<ItemTexts>()
                val keep = { items: List<ItemTexts> ->
                    kept(c, s, told(items, store, pool, shown), answered)
                    progress.advance(items.size.toLong())
                }
                streamed(file, "SELECT internal_id${columns.joinToString("") { ", $it" }} FROM item", null) { r ->
                    val id = r.getLong(1)
                    val work = workOf[id] ?: return@streamed
                    if (work in answered) return@streamed
                    val own = columns.indices.mapNotNull { k -> r.getString(k + 2) }
                    portion += ItemTexts(id, work, own, chapters[id].orEmpty())
                    if (portion.size >= PORTION) keep(portion.toList()).also { portion.clear() }
                }
                if (portion.isNotEmpty()) keep(portion)
            }
            progress.ended()
        }
    }

    /** The items [items] told side by side: of each, the language its texts tell where its list shows another. */
    private fun told(
        items: List<ItemTexts>,
        store: PartStore,
        pool: ExecutorService,
        shown: Map<Long, String>,
    ): List<Pair<ItemTexts, String>> =
        items
            .map { item -> pool.submit<Pair<ItemTexts, String>?> { languageOf(item, store, shown[item.id]) } }
            .mapNotNull { it.get() }

    /** The language the texts of the [item] tell, unless it is the one [shown]. */
    private fun languageOf(item: ItemTexts, store: PartStore, shown: String?): Pair<ItemTexts, String>? {
        val read =
            item.own.asSequence().map { TextForm.NORMALIZED.of(it) } +
                item.chapters.asSequence().mapNotNull { store.text(item.id.toString(), it, TextForm.NORMALIZED) }
        return TextLanguage.of(read)?.takeIf { it != shown }?.let { item to it }
    }

    /**
     * The languages [told] answered on as an agent answers, each work once, the works dated as their answers changed.
     */
    private fun kept(
        c: Connection,
        s: LanguageSourceFile,
        told: List<Pair<ItemTexts, String>>,
        answered: MutableSet<Long>,
    ) {
        val now = Timestamp.from(Instant.now())
        val works = told.filter { (item, _) -> answered.add(item.work) }
        if (works.isEmpty()) return
        c.prepareStatement(
                "MERGE INTO work_facet_correction (work, facet, value_key, added, corrected_at, said_by) " +
                    "KEY (work, facet, value_key) VALUES (?, ?, ?, TRUE, ?, ?)"
            )
            .use { st ->
                works.forEach { (item, language) ->
                    batched(st, item.work, s.field, language, now, TextLanguage.TELLER)
                }
                st.executeBatch()
            }
        c.prepareStatement("UPDATE normalized_work SET changed_at = ?, answers_at = ? WHERE id = ?").use { st ->
            works.forEach { (item, _) ->
                batched(st, now, now, item.work)
            }
            st.executeBatch()
        }
    }

    /** The first value of the field of every item of the source [s] the index of the list holds: item to it. */
    private fun shownOf(s: LanguageSourceFile): Map<Long, String> {
        val out = HashMap<Long, String>()
        val readOnly = Properties().apply { setProperty("duckdb.read_only", "true") }
        val prefix = "${s.id}/"
        DriverManager.getConnection("jdbc:duckdb:${s.listIndex.toAbsolutePath()}", readOnly).use { d ->
            streamed(d, "SELECT item_key, value_key FROM item_value WHERE facet = ? AND pos = 0", s.filterId) {
                val key = it.getString(1)
                if (key.startsWith(prefix)) out[key.substring(prefix.length).toLong()] = it.getString(2)
            }
        }
        return out
    }

    /** Of every item of the source's [file] with a text on its site, its parts not taken off, in their order. */
    private fun chaptersOf(file: Connection): Map<Long, List<String>> {
        val out = HashMap<Long, MutableList<String>>()
        streamed(
            file,
            "SELECT item_id, part_id FROM part WHERE content_hash IS NOT NULL AND taken_off_at IS NULL " +
                "ORDER BY item_id, position",
            null,
        ) {
            out.getOrPut(it.getLong(1)) { ArrayList() } += it.getString(2)
        }
        return out
    }

    /** Of the columns [asked] of the items' own texts, those the source's [file] has. */
    private fun columnsOf(file: Connection, asked: List<String>): List<String> {
        val has = HashSet<String>()
        streamed(file, "SELECT column_name FROM information_schema.columns WHERE table_name = 'ITEM'", null) {
            has += it.getString(1)
        }
        return asked.filter { it in has }
    }

    /** An item read: its number, its work, its own texts and its chapters' ids in their order. */
    private class ItemTexts(val id: Long, val work: Long, val own: List<String>, val chapters: List<String>)

    private companion object {
        /** The items told and kept at once. */
        const val PORTION = 1000

        /** The name the search's plugin answered by before the application told the languages itself. */
        const val SEARCH_TELLER = "lucene/opennlp-langdetect-183"

        /** A row of the [values] of the statement [st]'s parameters in their order, added to its batch. */
        fun batched(st: PreparedStatement, vararg values: Any) {
            values.forEachIndexed { k, v -> st.setObject(k + 1, v) }
            st.addBatch()
        }

        /** A connection of its own to the H2 file [file] — without its `.mv.db` —, the caller's to close. */
        fun fileOf(file: Path): Connection =
            DriverManager.getConnection(
                "jdbc:h2:file:${file.toAbsolutePath().toString().replace('\\', '/')};DB_CLOSE_ON_EXIT=FALSE",
                "sa",
                "",
            )

        /** Every row of the [sql] of the connection [c], its one parameter [arg] if any, one at a time. */
        fun streamed(c: Connection, sql: String, arg: String?, row: (ResultSet) -> Unit) =
            c.prepareStatement(sql).use { s ->
                arg?.let { s.setString(1, it) }
                s.executeQuery().use { rs -> while (rs.next()) row(rs) }
            }
    }
}
