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

/**
 * THE DATA AS A START BACKED IT UP BEFORE A MIGRATION RAN: of the archives `backup-<yyyyMMdd-HHmmss>.zip` of the data
 * folder [root] — in its `backups`, where every start puts one before anything opens the databases, or in the folder
 * itself, where one was kept out of their rotation (`pre-V88-backup-….zip`) — and of the copies a stop left unzipped
 * (`backups/backup-<time>.tmp`), the newest taken before [moment], the time the migration was done.
 */
internal class BackupBefore(private val root: Path, private val moment: LocalDateTime) {

    /** The time and the place of the backup taken last before [moment]; null of none. */
    fun newest(): Pair<LocalDateTime, Path>? =
        (places(root.resolve(BACKUPS)) + places(root))
            .mapNotNull { p -> STAMPED.find(p.name)?.let { LocalDateTime.parse(it.groupValues[1], STAMP) to p } }
            .filter { (taken, _) -> taken.isBefore(moment) }
            .maxByOrNull { (taken, _) -> taken }

    /**
     * A read-only connection to the database file [name] (`dictionaries`) of the [backup]: an archive's unpacked beside
     * it first, the copy gone when the connection is ([Opened.close]); null when the backup has no such file.
     */
    fun open(backup: Path, name: String): Opened? {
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
    class Opened(val connection: Connection, private val unpacked: Path?) : AutoCloseable {
        override fun close() {
            connection.close()
            if (unpacked != null) {
                Files.deleteIfExists(unpacked)
                Files.deleteIfExists(unpacked.resolveSibling(unpacked.name.removeSuffix(DATABASE) + TRACE))
            }
        }
    }

    private companion object {
        const val BACKUPS = "backups"
        const val DATABASE = ".mv.db"
        const val TRACE = ".trace.db"
        val STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
        val STAMPED = Regex("backup-(\\d{8}-\\d{6})\\.(zip|tmp)$")

        fun places(folder: Path): List<Path> = if (folder.isDirectory()) folder.listDirectoryEntries() else emptyList()

        /** A connection reading the H2 file [file] — without its `.mv.db` — and writing nothing. */
        fun connected(file: Path): Connection =
            DriverManager.getConnection(
                "jdbc:h2:file:${file.toAbsolutePath().toString().replace('\\', '/')};ACCESS_MODE_DATA=r",
                "sa",
                "",
            )
    }
}
