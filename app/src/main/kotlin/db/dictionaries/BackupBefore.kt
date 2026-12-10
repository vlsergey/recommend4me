package db.dictionaries

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.sql.Connection
import java.sql.DriverManager
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.ZipFile
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(BackupBefore::class.java)

/**
 * THE DATA AS A START BACKED IT UP BEFORE A MIGRATION RAN: of the archives `backup-<yyyyMMdd-HHmmss>.zip` of the data
 * folder [root] — in its `backups`, where every start puts one before anything opens the databases, or in the folder
 * itself, where one was kept out of their rotation (`pre-V88-backup-….zip`) — and of the copies a stop left unzipped
 * (`backups/backup-<time>.tmp`), the newest taken before [moment], the time the migration was done.
 */
internal class BackupBefore(private val root: Path, private val moment: LocalDateTime) {

    /**
     * What [read] reads of the database file [name] (`dictionaries`) of the backup taken last before [moment], by a
     * connection that writes nothing; refused when there is no such backup or no such file in it.
     */
    fun <T> read(name: String, read: (Connection) -> T): T {
        val (taken, place) = newest() ?: error("No backup of the data taken before $moment")
        val opened = open(place, name) ?: error("No $name in the backup $place")
        log.info("The {} read as the backup {} taken at {} keeps it", name, place, taken)
        return opened.use { read(it.connection) }
    }

    /** The time and the place of the backup taken last before [moment]; null of none. */
    private fun newest(): Pair<LocalDateTime, Path>? =
        (places(root.resolve(BACKUPS)) + places(root))
            .mapNotNull { p -> STAMPED.find(p.name)?.let { LocalDateTime.parse(it.groupValues[1], STAMP) to p } }
            .filter { (taken, _) -> taken.isBefore(moment) }
            .maxByOrNull { (taken, _) -> taken }

    /**
     * A read-only connection to the database file [name] (`dictionaries`) of the [backup]: an archive's unpacked beside
     * it first, the copy gone when the connection is ([Opened.close]); null when the backup has no such file.
     */
    private fun open(backup: Path, name: String): Opened? {
        val file = "$name$DATABASE"
        if (backup.isDirectory())
            return backup.resolve(file).takeIf { it.exists() }?.let { Opened(connected(backup.resolve(name)), null) }
        val unpacked = backup.resolveSibling("${backup.name}-$file")
        val found =
            ZipFile(backup.toFile()).use { zip ->
                zip.getEntry(file)?.also { entry ->
                    zip.getInputStream(entry).use { Files.copy(it, unpacked, StandardCopyOption.REPLACE_EXISTING) }
                }
            }
        return found?.let { Opened(connected(unpacked.resolveSibling(unpacked.name.removeSuffix(DATABASE))), unpacked) }
    }

    /** A connection to a database of a backup, and the file unpacked for it, deleted as it closes. */
    private class Opened(val connection: Connection, private val unpacked: Path?) : AutoCloseable {
        override fun close() {
            connection.close()
            if (unpacked != null) {
                Files.deleteIfExists(unpacked)
                Files.deleteIfExists(unpacked.resolveSibling(unpacked.name.removeSuffix(DATABASE) + TRACE))
            }
        }
    }

    companion object {
        /** When the migration [version] of the file of the connection [c] ran; null of a file made after it. */
        fun ranAt(c: Connection, version: String): LocalDateTime? =
            c.prepareStatement(
                    "SELECT \"installed_on\" FROM \"flyway_schema_history\" WHERE \"version\" = ? AND \"type\" = 'SQL'"
                )
                .use { s ->
                    s.setString(1, version)
                    s.executeQuery().use { r -> if (r.next()) r.getTimestamp(1).toLocalDateTime() else null }
                }

        private const val BACKUPS = "backups"
        private const val DATABASE = ".mv.db"
        private const val TRACE = ".trace.db"
        private val STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
        private val STAMPED = Regex("backup-(\\d{8}-\\d{6})\\.(zip|tmp)$")

        private fun places(folder: Path): List<Path> =
            if (folder.isDirectory()) folder.listDirectoryEntries() else emptyList()

        /** A connection reading the H2 file [file] — without its `.mv.db` — and writing nothing. */
        private fun connected(file: Path): Connection =
            DriverManager.getConnection(
                "jdbc:h2:file:${file.toAbsolutePath().toString().replace('\\', '/')};ACCESS_MODE_DATA=r",
                "sa",
                "",
            )
    }
}
