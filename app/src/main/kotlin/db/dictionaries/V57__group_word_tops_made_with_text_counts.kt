package db.dictionaries

import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.manner.MannerGroups
import io.github.vlsergey.recommend4me.manner.MannerTops
import io.github.vlsergey.recommend4me.manner.WordSums
import io.github.vlsergey.recommend4me.manner.WordTop
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.ResultSet
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V57__group_word_tops_made_with_text_counts::class.java)

/** A source whose items name their authors: its id, its file without its `.mv.db`, its facet of the authors. */
class SourceAuthors(val id: String, val file: Path, val facet: String)

/** A content type whose authors and series a migration makes the tops of: its id, its folder, its sources. */
class TypeAuthors(val id: String, val folder: Path, val sources: List<SourceAuthors>)

/**
 * THE TOPS OF THE WORDS OF EVERY NORMALIZED AUTHOR AND SERIES MADE WITH WHAT THEIR TEXTS ARE MADE OF (owner,
 * 2026-12-02: "it could be done by a migration too, going over every author and series"), of the tops of their works
 * counted with them ([V56__work_text_counts_counted]): of every content type [types], every author's works — the works
 * of the items naming the authors of the sites bound to them —, every series' works, their tops summed ([WordSums]) and
 * kept on the group with what they were made of ([MannerGroups.madeOf]) and their texts' counts beside them
 * ([TextCounts]); a group of no work with a top, none. What a group is made of read once a source, its works' tops a
 * portion of groups at a time; its progress told in the log once a minute. Broken off, it goes on: a group whose top
 * was made of the same and has its texts' counts is not made again. A migration of the application's own code, given
 * the files it reads, each opened by it and closed before the application opens it.
 */
@Suppress("ClassName")
class V57__group_word_tops_made_with_text_counts(private val types: List<TypeAuthors>) : BaseJavaMigration() {

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) = types.forEach { made(context.connection, it) }

    private fun made(c: Connection, type: TypeAuthors) {
        val sources = type.sources.filter { Files.exists(Path.of("${it.file}.mv.db")) }
        if (!Files.isDirectory(type.folder.resolve(MannerTops.FOLDER))) return
        val works = worksOf(c, sources)
        val authors = HashMap<Long, MutableSet<Long>>()
        sources.forEach { s -> fileOf(s.file).use { authorsOf(it, c, s, works, authors) } }
        val series = seriesOf(c, type.id)
        MannerTops(type.folder).use { tops ->
            made(c, type.id, AUTHOR, authors, tops)
            made(c, type.id, SERIES, series, tops)
        }
    }

    /** Of every group of the [table] — its works [groups] —, its top made where what it was made of is other. */
    private fun made(c: Connection, typeId: String, table: String, groups: Map<Long, Set<Long>>, tops: MannerTops) {
        val stored = storedOf(c, table)
        val progress = LoggedProgress(log, "$typeId: the tops of the words of the $table", groups.size.toLong())
        var written = 0
        c.prepareStatement("UPDATE $table SET word_top = ?, word_top_made = ?, text_counts = ? WHERE id = ?").use { up
            ->
            groups.entries.chunked(PORTION).forEach { portion ->
                written += portionMade(up, portion, stored, tops)
                progress.advance(portion.size.toLong())
                up.executeBatch()
                if (!c.autoCommit) c.commit()
            }
        }
        progress.ended()
        log.info("{}: the tops of {} of the {} made with what their texts are made of", typeId, written, table)
    }

    /**
     * Of the groups of the [portion] — of what each was made of, [stored] —, every top to be made again put in the
     * batch of the update [up]; how many.
     */
    private fun portionMade(
        up: PreparedStatement,
        portion: List<Map.Entry<Long, Set<Long>>>,
        stored: Map<Long, Stored>,
        tops: MannerTops,
    ): Int {
        val kept = tops.works.of(portion.flatMap { it.value }.distinct())
        var written = 0
        portion.forEach { (group, own) ->
            val found = own.sorted().mapNotNull { work -> kept[work]?.let { work to it } }
            val madeOf = MannerGroups.madeOf(found)
            val before = stored[group]
            if (madeOf != before?.made || (madeOf != null && before?.counted != true)) {
                val top = madeOf?.let {
                    WordSums().also { sums -> found.forEach { sums.add(it.second.top) } }.top(WordTop.WORDS)
                }
                up.setBytes(TOP, top?.pack())
                up.setString(MADE, madeOf)
                up.setBytes(TEXT, top?.text?.pack())
                up.setLong(ID, group)
                up.addBatch()
                written++
            }
        }
        return written
    }

    /** What a group's top was made of, and whether its texts' counts are kept. */
    private class Stored(val made: String, val counted: Boolean)

    private companion object {
        const val AUTHOR = "normalized_author"
        const val SERIES = "normalized_series"

        /** The groups whose works' tops are read at once: memory, not meaning. */
        const val PORTION = 500

        /**
         * The places of the parameters of the update of a group: its top, what it was made of, its texts' counts, its
         * id.
         */
        const val TOP = 1
        const val MADE = 2
        const val TEXT = 3
        const val ID = 4

        /** Of every group of the [table] of a top, what it was made of, and whether its texts' counts are kept. */
        fun storedOf(c: Connection, table: String): Map<Long, Stored> {
            val out = HashMap<Long, Stored>()
            streamed(
                c,
                "SELECT id, word_top_made, text_counts IS NOT NULL AS counted FROM $table " +
                    "WHERE word_top_made IS NOT NULL",
            ) {
                out[it.getLong("id")] = Stored(it.getString("word_top_made"), it.getBoolean("counted"))
            }
            return out
        }

        /** Of every item of the [sources] bound to a work, the work's number: item's key to it. */
        fun worksOf(c: Connection, sources: List<SourceAuthors>): Map<ItemKey, Long> {
            val out = HashMap<ItemKey, Long>()
            sources.forEach { s ->
                c.prepareStatement("SELECT item, normalized FROM site_work WHERE source = ?").use { st ->
                    st.setString(1, s.id)
                    st.executeQuery().use { rs -> while (rs.next()) out[ItemKey(s.id, rs.getLong(1))] = rs.getLong(2) }
                }
            }
            return out
        }

        /**
         * Of the source [s], of its file [file], every item naming an author of the site bound to a normalized one: the
         * item's work put among the author's, in [out].
         */
        fun authorsOf(
            file: Connection,
            c: Connection,
            s: SourceAuthors,
            works: Map<ItemKey, Long>,
            out: MutableMap<Long, MutableSet<Long>>,
        ) {
            val bound = HashMap<String, Long>()
            c.prepareStatement("SELECT author, normalized FROM site_author WHERE source = ?").use { st ->
                st.setString(1, s.id)
                st.executeQuery().use { rs -> while (rs.next()) bound[rs.getString(1)] = rs.getLong(2) }
            }
            file.prepareStatement("SELECT item_id, value_key FROM item_facet WHERE facet = ?").use { st ->
                st.setString(1, s.facet)
                st.executeQuery().use { rs ->
                    while (rs.next()) {
                        val author = bound[rs.getString(2)]
                        val work = works[ItemKey(s.id, rs.getLong(1))]
                        if (author != null && work != null) out.getOrPut(author) { HashSet() } += work
                    }
                }
            }
        }

        /** Every series of the content type [typeId] and its works: series to them. */
        fun seriesOf(c: Connection, typeId: String): Map<Long, Set<Long>> {
            val out = HashMap<Long, MutableSet<Long>>()
            c.prepareStatement(
                    "SELECT s.id, w.work FROM normalized_series s JOIN normalized_series_work w ON w.series = s.id " +
                        "WHERE s.content_type = ?"
                )
                .use { st ->
                    st.setString(1, typeId)
                    st.executeQuery().use { rs ->
                        while (rs.next()) out.getOrPut(rs.getLong(1)) { HashSet() } += rs.getLong(2)
                    }
                }
            return out
        }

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
