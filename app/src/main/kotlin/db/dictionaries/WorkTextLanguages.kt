package db.dictionaries

import io.github.vlsergey.recommend4me.language.TextLanguage
import io.github.vlsergey.recommend4me.part.PartStore
import io.github.vlsergey.recommend4me.text.TextForm
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.Timestamp
import java.util.concurrent.ExecutorService

/**
 * A source a migration tells the languages of the works of: its id, its file without its `.mv.db`, its folder of the
 * store of texts, the columns of its items' own prose, the field the language of its works' texts is in — its key and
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

/** An item read: its number, its work, its own prose and its chapters' ids in their order. */
internal class ItemTexts(val id: Long, val work: Long, val own: List<String>, val chapters: List<String>)

/**
 * THE TEXTS OF THE SITES' ITEMS AS THE MIGRATIONS TELLING THEIR WORKS' LANGUAGES READ THEM ([V92__work_languages_told],
 * [V93__work_languages_told_again]): of a source's file its items' own prose and their chapters, a thousand items at a
 * time, each portion's languages told side by side ([TextLanguage]), as the application tells them of an item written
 * ([io.github.vlsergey.recommend4me.language.WorkLanguages]); the answers written and the works dated as their answers
 * changed.
 */
internal object WorkTextLanguages {
    /** The items read and told at once. */
    const val PORTION = 1000

    /** Of every item of the source's [file] with a text on its site, its parts not taken off, in their order. */
    fun chaptersOf(file: Connection): Map<Long, List<String>> {
        val out = HashMap<Long, MutableList<String>>()
        streamed(
            file,
            "SELECT item_id, part_id FROM part WHERE content_hash IS NOT NULL AND taken_off_at IS NULL " +
                "ORDER BY item_id, position",
        ) {
            out.getOrPut(it.getLong(1)) { ArrayList() } += it.getString(2)
        }
        return out
    }

    /**
     * Every item of the source's [file] the [wanted] takes by its number and its work — of [workOf], an item of none
     * left out — with its own prose of the [columns] and its [chapters], handed [portion] by portion of [PORTION].
     */
    fun items(
        file: Connection,
        columns: List<String>,
        chapters: Map<Long, List<String>>,
        workOf: Map<Long, Long>,
        wanted: (Long, Long) -> Boolean,
        portion: (List<ItemTexts>) -> Unit,
    ) {
        val had = HashSet<String>()
        streamed(file, "SELECT column_name FROM information_schema.columns WHERE table_name = 'ITEM'") {
            had += it.getString(1)
        }
        val read = columns.filter { it in had }
        val items = ArrayList<ItemTexts>()
        streamed(file, "SELECT internal_id${read.joinToString("") { ", $it" }} FROM item") { r ->
            val id = r.getLong(1)
            val work = workOf[id]
            if (work == null || !wanted(id, work)) return@streamed
            items += ItemTexts(id, work, read.indices.mapNotNull { k -> r.getString(k + 2) }, chapters[id].orEmpty())
            if (items.size >= PORTION) portion(items.toList()).also { items.clear() }
        }
        if (items.isNotEmpty()) portion(items)
    }

    /** The language every one of the [items] tells, none of too little prose, told side by side on the [pool]. */
    fun told(items: List<ItemTexts>, store: PartStore, pool: ExecutorService): List<Pair<ItemTexts, String?>> =
        items.map { item -> pool.submit<Pair<ItemTexts, String?>> { item to languageOf(item, store) } }.map { it.get() }

    /** The language the prose of the [item] tells, read in its order till it is sure. */
    private fun languageOf(item: ItemTexts, store: PartStore): String? =
        TextLanguage.of(
            item.own.asSequence().map { TextForm.NORMALIZED.of(it) } +
                item.chapters.asSequence().mapNotNull { store.text(item.id.toString(), it, TextForm.NORMALIZED) }
        )

    /** The [answers] — work to language — written on the [field] as the teller answers, [now]. */
    fun answered(c: Connection, field: String, answers: List<Pair<Long, String>>, now: Timestamp) =
        c.prepareStatement(
                "MERGE INTO work_facet_correction (work, facet, value_key, added, corrected_at, said_by) " +
                    "KEY (work, facet, value_key) VALUES (?, ?, ?, TRUE, ?, ?)"
            )
            .use { st ->
                answers.forEach { (work, language) -> batched(st, work, field, language, now, TextLanguage.TELLER) }
                st.executeBatch()
            }

    /** The [works] dated as their answers changed [now], for what follows of them to be done. */
    fun dated(c: Connection, works: Collection<Long>, now: Timestamp) =
        c.prepareStatement("UPDATE normalized_work SET changed_at = ?, answers_at = ? WHERE id = ?").use { st ->
            works.forEach { batched(st, now, now, it) }
            st.executeBatch()
        }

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

    /** Every row of the [sql] of the connection [c], of its parameters [args], one at a time. */
    fun streamed(c: Connection, sql: String, vararg args: String, row: (ResultSet) -> Unit) =
        c.prepareStatement(sql).use { s ->
            args.forEachIndexed { k, a -> s.setString(k + 1, a) }
            s.executeQuery().use { rs -> while (rs.next()) row(rs) }
        }
}
