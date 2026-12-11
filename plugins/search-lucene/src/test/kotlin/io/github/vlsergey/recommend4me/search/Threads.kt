package io.github.vlsergey.recommend4me.search

import java.util.concurrent.Executors

/**
 * What a test lends the index for a writing, as the application lends its own: four threads, each document on whichever
 * is free — what the writer is given at once.
 */
object Threads : IndexWriting {
    override fun <T> sideBySide(tasks: List<() -> T>): List<T> =
        Executors.newFixedThreadPool(THREADS).use { pool -> tasks.map { pool.submit<T> { it() } }.map { it.get() } }

    private const val THREADS = 4
}
