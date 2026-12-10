package db.dictionaries

import java.nio.file.Path
import java.sql.Connection
import java.time.LocalDateTime
import java.time.ZoneId
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V89__character_versions_parted::class.java)

/**
 * THE CHARACTERS "BASED ON" MADE ONE PARTED AGAIN (2026-12-10): V88 read what every character of Wikidata is based on
 * (P144) as the characters it is a version of, and merged it into its original — and by the items based on two
 * characters (Amalgam's Super-Soldier, of Superman and of Captain America), from universe to universe, it merged
 * different characters into one: Superman held nineteen entries, Captain America, Bizarro and Ultraman among them, the
 * answers on them moved to Superman's number. What a merge moved is kept nowhere but in the backup a start takes before
 * its migrations ([BackupBefore]): of the backup taken last before V88 ran, every character merged since is parted as
 * it was, its entries, its number and its answers ([CharactersParted]). A version is merged no more by Wikidata's word
 * alone, and what V88 read and decided of the versions goes: every universe read anew, as V88 had them read. A file V88
 * ran on with no backup before it fails the start: no character could be told apart then, and none is guessed. Done in
 * one transaction: the characters merged are some hundreds.
 */
@Suppress("ClassName")
class V89__character_versions_parted(private val data: Path) : BaseJavaMigration() {

    override fun migrate(context: Context) {
        val c = context.connection
        val ran = ranAt(c)
        c.createStatement().use { s ->
            s.execute("UPDATE universe_character SET main_id = NULL WHERE main_id = original_id")
            s.execute(
                "UPDATE universe_character SET version_of = NULL, original_id = NULL " +
                    "WHERE version_of IS NOT NULL OR original_id IS NOT NULL"
            )
            s.execute("UPDATE universe SET languages = NULL")
        }
        if (ran == null) return
        val backups = BackupBefore(data, ran)
        val (taken, place) =
            backups.newest() ?: error("No backup of the data before V88 ran at $ran: the characters it merged unknown")
        val opened = backups.open(place, DICTIONARIES) ?: error("No dictionaries in the backup $place")
        log.info("The characters merged since {} parted as the backup {} keeps them", taken, place)
        opened.use { CharactersParted(c, it.connection, ran.atZone(ZoneId.systemDefault()).toOffsetDateTime()).part() }
    }

    /** When V88 ran on this file; null of a file made after it. */
    private fun ranAt(c: Connection): LocalDateTime? =
        c.prepareStatement(
                "SELECT \"installed_on\" FROM \"flyway_schema_history\" WHERE \"version\" = '88' AND \"type\" = 'SQL'"
            )
            .use { s ->
                s.executeQuery().use { r -> if (r.next()) r.getTimestamp(1).toLocalDateTime() else null }
            }

    private companion object {
        const val DICTIONARIES = "dictionaries"
    }
}
