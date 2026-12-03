package db.dictionaries

import io.github.vlsergey.recommend4me.manner.MannerTops
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context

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

    override fun migrate(context: Context) = types.forEach { type ->
        WorkTopsCount { kept, made -> kept?.made != made }
            .count(context.connection, type) { tops -> tops.markMade(MannerTops.WORKS) }
    }
}
