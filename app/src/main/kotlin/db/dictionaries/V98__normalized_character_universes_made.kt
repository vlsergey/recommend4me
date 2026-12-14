package db.dictionaries

import io.github.vlsergey.recommend4me.preferences.CatalogueRenameRepository
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import io.github.vlsergey.recommend4me.universe.UniverseRepository
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.jooq.DSLContext
import org.jooq.SQLDialect
import org.jooq.impl.DSL
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V98__normalized_character_universes_made::class.java)

/**
 * THE NORMALIZED CHARACTERS OF EVERY UNIVERSE WHOSE CHARACTERS ARE READ MADE (owner, 2026-12-14: "this had to be done
 * by a migration, of course"): of a database V97 gave the table and the column of names, every universe whose
 * characters are read and that has no row made as the application makes it at every write changing what its characters
 * are ([io.github.vlsergey.recommend4me.universe.UniverseCast.remake]) — so no work of the queue reads a universe of no
 * row. The entries' names in the user's [languages], the names the user gave them read of the [preferences]. Done
 * [PORTION] universes at a time, each kept as it is done, how far told in the log once a minute; at its end a report:
 * the universes, the rows and the characters made, how many of them named, and the time.
 */
@Suppress("ClassName")
class V98__normalized_character_universes_made(
    private val preferences: DSLContext,
    private val languages: List<String>,
) : BaseJavaMigration() {

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) {
        val db = DSL.using(context.connection, SQLDialect.H2)
        val unmade =
            db.fetch(
                    "SELECT id FROM fandom WHERE characters AND NOT EXISTS " +
                        "(SELECT 1 FROM normalized_character_universe u WHERE u.universe = fandom.id) ORDER BY id"
                )
                .map { (it.get(0) as Number).toLong() }
        val started = System.currentTimeMillis()
        if (unmade.isNotEmpty()) {
            val cast = UniverseRepository(db, languages, CatalogueRenameRepository(preferences)).cast
            val progress = LoggedProgress(log, "the characters of the universes made", unmade.size.toLong())
            unmade.chunked(PORTION).forEach {
                cast.remake(it)
                progress.advance(it.size.toLong())
            }
        }
        log.info(
            "The characters of {} universes made: {} rows, {} of them ignored, {} characters, {} with names, in {} s",
            unmade.size,
            count(db, "SELECT COUNT(*) FROM normalized_character_universe"),
            count(db, "SELECT COUNT(*) FROM normalized_character_universe WHERE ignored"),
            count(db, "SELECT COUNT(DISTINCT character) FROM normalized_character_universe"),
            count(db, "SELECT COUNT(*) FROM normalized_character WHERE names IS NOT NULL"),
            (System.currentTimeMillis() - started) / MILLIS,
        )
    }

    private fun count(db: DSLContext, sql: String): Long = (db.fetchOne(sql)!!.get(0) as Number).toLong()

    private companion object {
        /** The universes made in one go: their entries read together. */
        const val PORTION = 20
        const val MILLIS = 1000
    }
}
