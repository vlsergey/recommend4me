package io.github.vlsergey.recommend4me.database

import io.github.vlsergey.recommend4me.task.Requests
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import org.h2.store.fs.FileBase
import org.h2.store.fs.FilePath
import org.h2.store.fs.FilePathWrapper

/**
 * THE PAGES OF A DATABASE'S FILE READ FOR THE BROWSER'S REQUESTS FIRST (owner, 2026-11-30): a file of H2 is read
 * through one channel, one read at a time (on Windows the channel's positional reads share its lock), and on the hard
 * disk a page is a seek of milliseconds — while the queue's works read a source's file by thousands of pages, a page of
 * the list waited behind them, 5 to 20 s and more. Every read and write of a file opened by [url] takes its turn
 * ([Turns]): a thread serving a request of the browser ([Requests.serving]) goes before every other one waiting; the
 * others go in between, and while requests keep asking one goes after [MAX_YIELD_NANOS] of yielding at most, so the
 * background is slowed, never stopped. A turn is one read or write, the time of one seek.
 */
internal class RequestsFirst : FilePathWrapper() {
    override fun getScheme(): String = SCHEME

    override fun open(mode: String): FileChannel = TurnedChannel(super.open(mode), Turns())

    companion object {
        private const val SCHEME = "requestsFirst"

        /** The longest a work yields to requests before one read of its own. */
        const val MAX_YIELD_NANOS = 1_000_000_000L

        init {
            FilePath.register(RequestsFirst())
        }

        /** The name H2 opens [path] by, through this file system: its reads and writes in turns. */
        fun url(path: String): String = "$SCHEME:$path"
    }
}

/**
 * WHO GOES NEXT TO A FILE: one read or write at a time; a request of the browser before the rest waiting, the rest in
 * their own order. A work waits for requests [RequestsFirst.MAX_YIELD_NANOS] at most, then takes the next turn.
 */
internal class Turns(private val first: () -> Boolean = Requests::serving) {
    private val lock = ReentrantLock()
    private val free = lock.newCondition()
    private var busy = false
    private var asking = 0

    /** [io] done in its turn. */
    fun <T> take(io: () -> T): T {
        val request = first()
        var interrupted = false
        lock.withLock {
            if (request) asking++
            try {
                var yielded = 0L
                while (busy || yields(request, yielded)) {
                    val started = System.nanoTime()
                    try {
                        free.awaitNanos(TICK_NANOS)
                    } catch (_: InterruptedException) {
                        // Kept for the caller: H2 and its channel see it as they would have
                        interrupted = true
                    }
                    if (!request && asking > 0) yielded += System.nanoTime() - started
                }
                busy = true
            } finally {
                if (request) asking--
            }
        }
        try {
            return io()
        } finally {
            lock.withLock {
                busy = false
                free.signalAll()
            }
            if (interrupted) Thread.currentThread().interrupt()
        }
    }

    /** Whether a thread not serving a request, after [yielded] nanoseconds, waits on for the requests asking. */
    private fun yields(request: Boolean, yielded: Long): Boolean =
        !request && asking > 0 && yielded < RequestsFirst.MAX_YIELD_NANOS

    private companion object {
        /** How long a waiting thread sleeps before it looks again, whatever woke it or not. */
        const val TICK_NANOS = 50_000_000L
    }
}

/** A channel of H2 whose reads and writes take their [turns]; the rest as the [base] does it. */
private class TurnedChannel(private val base: FileChannel, private val turns: Turns) : FileBase() {
    override fun read(dst: ByteBuffer): Int = turns.take { base.read(dst) }

    override fun read(dst: ByteBuffer, position: Long): Int = turns.take { base.read(dst, position) }

    override fun write(src: ByteBuffer): Int = turns.take { base.write(src) }

    override fun write(src: ByteBuffer, position: Long): Int = turns.take { base.write(src, position) }

    override fun position(): Long = base.position()

    override fun position(newPosition: Long): FileChannel = apply { base.position(newPosition) }

    override fun size(): Long = base.size()

    override fun truncate(size: Long): FileChannel = apply { turns.take { base.truncate(size) } }

    override fun force(metaData: Boolean) = turns.take { base.force(metaData) }

    override fun tryLock(position: Long, size: Long, shared: Boolean): FileLock? = base.tryLock(position, size, shared)

    override fun implCloseChannel() = base.close()
}
