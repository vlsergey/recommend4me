package db.dictionaries

import db.dictionaries.WorkTextLanguages.streamed
import io.github.vlsergey.recommend4me.language.TextLanguage
import io.github.vlsergey.recommend4me.part.PartStore
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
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
        WorkTextLanguages.fileOf(s.file).use { file ->
            val progress = LoggedProgress(log, "${s.id}: the languages of the works told", workOf.size.toLong())
            PartStore(s.folder).use { store ->
                val chapters = WorkTextLanguages.chaptersOf(file)
                WorkTextLanguages.items(file, s.textColumns, chapters, workOf, { _, work -> work !in answered }) {
                    val told = WorkTextLanguages.told(it, store, pool)
                    // Each work once, of a language its list shows not
                    val answers = told.mapNotNull { (item, language) ->
                        language
                            ?.takeIf { l -> l != shown[item.id] && answered.add(item.work) }
                            ?.let { item.work to it }
                    }
                    if (answers.isNotEmpty()) {
                        val now = Timestamp.from(Instant.now())
                        WorkTextLanguages.answered(c, s.field, answers, now)
                        WorkTextLanguages.dated(c, answers.map { a -> a.first }, now)
                    }
                    progress.advance(it.size.toLong())
                }
            }
            progress.ended()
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

    private companion object {
        /** The name the search's plugin answered by before the application told the languages itself. */
        const val SEARCH_TELLER = "lucene/opennlp-langdetect-183"
    }
}
