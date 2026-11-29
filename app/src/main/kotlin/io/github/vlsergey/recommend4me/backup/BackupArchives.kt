package io.github.vlsergey.recommend4me.backup

import io.github.vlsergey.recommend4me.background.Background
import io.github.vlsergey.recommend4me.folder.DataFolder
import java.nio.file.Path
import kotlin.io.path.exists
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(BackupArchives::class.java)

/**
 * THE PLAIN COPIES OF THE START ZIPPED ([StartupBackup.compress]) while the application runs, begun by the background
 * once it is ready — the copy itself is taken before anything opens the databases, before the background is; the newest
 * [keep] archives kept.
 */
@Component
class BackupArchives(
    private val folder: DataFolder,
    private val background: Background,
    @Value("\${recommend4me.backup.keep:10}") private val keep: Int,
) {
    @EventListener(ApplicationReadyEvent::class)
    fun ready() {
        val backups = folder.backups
        if (!backups.exists()) return
        background.start("backup") { zip(backups) }
    }

    // A BOUNDARY: whatever fails in the archive — a file locked, the disk — is logged, the application goes on
    @Suppress("TooGenericExceptionCaught")
    private fun zip(backups: Path) {
        try {
            StartupBackup.compress(backups, keep)
        } catch (e: Exception) {
            log.error("Unable to zip the backups in {}", backups.toAbsolutePath(), e)
        }
    }
}
