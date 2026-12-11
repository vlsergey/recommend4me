package io.github.vlsergey.recommend4me.search

import java.util.concurrent.Executors

/**
 * The threads a test lends the index to write its documents side by side, as the application lends its own: four, each
 * document on whichever is free — what the writer and the detector of the languages are given at once.
 */
object Threads : SideBySide {
    override fun <T> run(tasks: List<() -> T>): List<T> =
        Executors.newFixedThreadPool(THREADS).use { pool -> tasks.map { pool.submit<T> { it() } }.map { it.get() } }

    private const val THREADS = 4
}
