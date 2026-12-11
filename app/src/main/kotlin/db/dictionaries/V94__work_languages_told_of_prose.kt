package db.dictionaries

import io.github.vlsergey.recommend4me.language.TextLanguage
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.Executors
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context

/**
 * THE LANGUAGE OF EVERY WORK TOLD OF ITS PROSE (owner, 2026-12-11: "for the existing ones, fill it in a migration — for
 * whom the current indexing does not fill it"; "deal with the languages"): of the [sources] — their schemas with the
 * application's layer, where the field of the language is — the answers the search's plugin gave before, by its own
 * name, made the application's teller's ([TextLanguage.TELLER]); those told of what is no prose, or named by a code of
 * old, told again ([WorkLanguagesToldAgain]); then every work of no answer on the field told ([WorkLanguagesTold]).
 * Every source read a thousand items at a time, the items of a portion told side by side on threads of the migration's
 * own — the application's threads ([io.github.vlsergey.recommend4me.background.Background]) are not there yet as the
 * databases are opened —, every portion kept as it is done. A migration of the application's own code, given the files
 * it reads, each opened by it and closed before the application opens it.
 */
@Suppress("ClassName")
class V94__work_languages_told_of_prose(private val sources: List<LanguageSourceFile>) : BaseJavaMigration() {

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) {
        val c = context.connection
        c.prepareStatement("UPDATE work_facet_correction SET said_by = ? WHERE said_by = ?").use {
            it.setString(1, TextLanguage.TELLER)
            it.setString(2, SEARCH_TELLER)
            it.executeUpdate()
        }
        val there = sources.filter { Files.exists(Path.of("${it.file}.mv.db")) }
        val pool = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors())
        try {
            there.forEach { WorkLanguagesToldAgain.again(c, it, pool) }
            there.forEach { WorkLanguagesTold.told(c, it, pool) }
        } finally {
            pool.shutdown()
        }
    }

    private companion object {
        /** The name the search's plugin answered by before the application told the languages itself. */
        const val SEARCH_TELLER = "lucene/opennlp-langdetect-183"
    }
}
