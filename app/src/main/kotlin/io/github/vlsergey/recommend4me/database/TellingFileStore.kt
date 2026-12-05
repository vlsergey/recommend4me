package io.github.vlsergey.recommend4me.database

import io.github.vlsergey.recommend4me.progress.LoggedProgress
import java.nio.ByteBuffer
import org.h2.mvstore.SFChunk
import org.h2.mvstore.SingleFileStore

/**
 * THE FILE A WASTED ONE IS WRITTEN ANEW INTO, TELLING HOW FAR IT IS: every byte H2 writes into it counted in
 * [progress], which tells the log once a minute. H2's compaction tells nothing of itself, and a start waits on it:
 * ficbook's file of 20 GB, two thirds of it live, was written anew at 6 MB/s on the disk of the data, the log silent
 * for most of an hour (owner, 2026-12-05). H2 opens the files of a compaction by the store it is given ([open]) — the
 * one it writes and the one it reads, which writes nothing — and writes from the threads of its own pool, so [progress]
 * is told under its own lock. The store given, of no file itself, H2 closes as it ends: it closes nothing.
 */
internal class TellingFileStore(private val progress: LoggedProgress) : SingleFileStore(HashMap()) {
    private var opened = false

    override fun open(fileName: String, readOnly: Boolean): SingleFileStore =
        TellingFileStore(progress).also { it.open(fileName, readOnly, null) }

    override fun open(fileName: String, readOnly: Boolean, encryptionKey: CharArray?) {
        super.open(fileName, readOnly, encryptionKey)
        opened = true
    }

    override fun close() {
        if (opened) super.close()
    }

    override fun writeFully(chunk: SFChunk?, pos: Long, src: ByteBuffer) {
        val bytes = src.remaining().toLong()
        super.writeFully(chunk, pos, src)
        synchronized(progress) { progress.advance(bytes) }
    }
}
