package db.source

import io.github.vlsergey.recommend4me.capture.CapturedPageRepository
import io.github.vlsergey.recommend4me.capture.PageSecrets
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import java.sql.PreparedStatement
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V10__page_secrets::class.java)

/**
 * The pages kept before [PageSecrets] stripped every page as it came: the scripts and the session tokens taken out of
 * them too, one page at a time.
 */
@Suppress("ClassName")
class V10__page_secrets : BaseJavaMigration() {

    override fun migrate(context: Context) {
        val connection = context.connection
        val urls =
            connection.createStatement().use { s ->
                s.executeQuery("SELECT url FROM captured_page").use { r ->
                    buildList { while (r.next()) add(r.getString(1)) }
                }
            }
        val read = connection.prepareStatement("SELECT html FROM captured_page WHERE url = ?")
        val write = connection.prepareStatement("UPDATE captured_page SET html = ? WHERE url = ?")
        val progress = LoggedProgress(log, "captured pages stripped of their secrets", urls.size.toLong())
        read.use {
            write.use {
                urls.forEach { url ->
                    strip(url, read, write)
                    progress.advance()
                }
            }
        }
        progress.ended()
    }

    /** The page kept at [url] read by [read], written by [write] stripped of its secrets — unless it had none. */
    private fun strip(url: String, read: PreparedStatement, write: PreparedStatement) {
        read.setString(1, url)
        val html =
            read.executeQuery().use { r -> if (r.next()) CapturedPageRepository.gunzip(r.getBytes(1)) else null }
                ?: return
        val stripped = PageSecrets.stripped(html)
        if (stripped === html) return
        write.setBytes(1, CapturedPageRepository.gzip(stripped))
        write.setString(2, url)
        write.executeUpdate()
    }
}
