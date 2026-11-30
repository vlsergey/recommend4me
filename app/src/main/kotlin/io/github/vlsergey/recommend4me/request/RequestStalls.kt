package io.github.vlsergey.recommend4me.request

import io.github.vlsergey.recommend4me.background.Background
import io.github.vlsergey.recommend4me.background.Rounds
import io.github.vlsergey.recommend4me.folder.DataFolder
import jakarta.annotation.PreDestroy
import java.lang.management.ManagementFactory
import java.lang.management.ThreadInfo
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.io.path.name
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(RequestStalls::class.java)

/**
 * A REQUEST STALLED, SEEN WHILE IT WAITS: what a request served for a minute waited for is gone once it is answered
 * (2026-11-30: the pool of a source's file taken whole, every request of it waiting 30 s and more for a connection, and
 * no stack of who held them — the process, started by the scheduler with the highest rights, refuses a debugger of the
 * user's). Every [ROUND] the requests served for [STALLED] or longer are looked for ([SlowRequests.servedLongerThan]);
 * of any, the stack of every thread of the process — what each waits for and holds — is written to a file of its own in
 * `stalls/` of the data folder, named in the log, at most once in [QUIET], the last [KEPT] files kept.
 */
@Component
class RequestStalls(
    private val requests: SlowRequests,
    private val background: Background,
    private val folder: DataFolder,
) {
    @Volatile private var rounds: Rounds? = null

    /** When the last file was written, of [System.nanoTime]: one in [QUIET]. */
    @Volatile private var written: Long? = null

    @EventListener(ApplicationReadyEvent::class)
    fun start() {
        rounds = background.every("requestStalls", ROUND, ROUND) { look(STALLED) }
    }

    @PreDestroy
    fun stop() {
        rounds?.stop(ROUND)
    }

    /** Of the requests served for [longest] or longer, the threads' stacks written: the file, or null of none. */
    fun look(longest: Duration): Path? {
        val stalled = requests.servedLongerThan(longest)
        val now = System.nanoTime()
        val last = written
        if (stalled.isEmpty() || (last != null && now - last < QUIET.toNanos())) return null
        written = now
        val file = folder.root.resolve(STALLS).resolve("${LocalDateTime.now().format(NAME)}.txt")
        Files.createDirectories(file.parent)
        // Every request with its own stack: a request is served on a virtual thread, which a dump of the JVM's threads
        // does not hold
        val head =
            stalled.entries.joinToString("\n") { (thread, served) ->
                "${served.what} on \"${thread.name}\" for ${(now - served.since) / NANOS_IN_MS} ms\n" +
                    thread.stackTrace.joinToString("") { "\tat $it\n" }
            }
        val threads = ManagementFactory.getThreadMXBean().dumpAllThreads(true, true)
        Files.writeString(file, head + "\n\n" + threads.joinToString("\n", transform = ::stackOf))
        log.warn("{} requests served {} s or longer, the threads' stacks in {}", stalled.size, longest.seconds, file)
        forgetOld(file.parent)
        return file
    }

    /** The files but the last [KEPT] deleted: their names are their times. */
    private fun forgetOld(stalls: Path) {
        val files = Files.list(stalls).use { all -> all.filter { it.name.endsWith(".txt") }.sorted().toList() }
        files.dropLast(KEPT).forEach(Files::deleteIfExists)
    }

    /** A thread as a dump of the JVM shows it, every frame of its stack, the locks it holds and waits for. */
    private fun stackOf(info: ThreadInfo): String = buildString {
        append('"').append(info.threadName).append("\" ").append(info.threadState)
        info.lockName?.let { append(" on ").append(it) }
        info.lockOwnerName?.let { append(" held by \"").append(it).append('"') }
        append('\n')
        info.stackTrace.forEachIndexed { depth, frame ->
            append("\tat ").append(frame).append('\n')
            info.lockedMonitors
                .filter { it.lockedStackDepth == depth }
                .forEach { append("\t- locked ").append(it).append('\n') }
        }
        info.lockedSynchronizers.forEach { append("\t- holds ").append(it).append('\n') }
    }

    companion object {
        private val ROUND: Duration = Duration.ofSeconds(5)
        private val STALLED: Duration = Duration.ofSeconds(10)
        private val QUIET: Duration = Duration.ofMinutes(1)
        private const val KEPT = 20
        private const val STALLS = "stalls"
        private const val NANOS_IN_MS = 1_000_000
        private val NAME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")
    }
}
