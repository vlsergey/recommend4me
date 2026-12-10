package db.dictionaries

import java.nio.file.Path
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
        val ran = BackupBefore.ranAt(c, V88)
        c.createStatement().use { s ->
            // A version's merge into its original goes; a pair's (#158) stays, of the user's word or the catalogue's
            s.execute(
                "UPDATE universe_character u SET main_id = NULL WHERE main_id = original_id " +
                    "AND (same_as IS NULL OR same_as <> main_id) AND NOT EXISTS (SELECT 1 FROM " +
                    "universe_character_choice ch WHERE ch.catalogue = u.catalogue " +
                    "AND ch.universe_id = u.universe_id AND ch.character_id = u.character_id " +
                    "AND ch.main_id IS NOT NULL)"
            )
            s.execute(
                "UPDATE universe_character SET version_of = NULL, original_id = NULL " +
                    "WHERE version_of IS NOT NULL OR original_id IS NOT NULL"
            )
            s.execute("UPDATE universe SET languages = NULL")
        }
        if (ran == null) return
        log.info("The characters merged since V88 ran at {} parted as the backup before it keeps them", ran)
        BackupBefore(data, ran).read(DICTIONARIES) { before ->
            CharactersParted(c, before, ran.atZone(ZoneId.systemDefault()).toOffsetDateTime()).part()
        }
    }

    private companion object {
        const val DICTIONARIES = "dictionaries"
        const val V88 = "88"
    }
}
