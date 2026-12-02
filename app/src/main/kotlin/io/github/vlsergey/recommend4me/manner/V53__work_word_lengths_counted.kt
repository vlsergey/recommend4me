package io.github.vlsergey.recommend4me.manner

import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context

/**
 * THE LENGTHS OF THE WORDS OF EVERY WORK'S TEXT COUNTED WITH ITS TOP (owner, 2026-12-02: "add to the manner the
 * distribution of the lengths of the words from 1 to 20 letters, normalized to 255"; "and 4 bytes the number of the
 * words counted"): of every content type [types], every work whose top was kept without the lengths of its words
 * ([WordLengths]) — every top made before — counted again of its text as the stage of the manners counts it, in one
 * pass along the keys of every source's store ([WorkTopsCount]); a work of a text or a language other than its top was
 * made of too, as the stage would. Broken off, it goes on: a top counted with its lengths is not counted again. The
 * tops of the authors and of the series are made again of them after, as the application starts ([MannerTops.GROUPS]).
 * A migration of the application's own code, given the files it reads, each opened by it and closed before the
 * application opens it.
 */
@Suppress("ClassName")
class V53__work_word_lengths_counted(private val types: List<TypeTexts>) : BaseJavaMigration() {

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) = types.forEach { type ->
        WorkTopsCount { kept, made -> kept == null || kept.made != made || kept.top.lengths == null }
            .count(context.connection, type)
    }
}
