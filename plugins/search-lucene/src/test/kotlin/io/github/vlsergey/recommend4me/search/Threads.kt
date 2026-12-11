package io.github.vlsergey.recommend4me.search

import io.github.vlsergey.recommend4me.item.ItemKey
import java.util.concurrent.Executors

/**
 * What a test lends the index for a writing, as the application lends its own: four threads, each document on whichever
 * is free — what the writer and the detector of the languages are given at once —, and the languages told of the works'
 * texts kept, [told], by whom.
 */
class Threads : IndexWriting {
    val told = HashMap<ItemKey, String>()
    val tellers = HashSet<String>()

    override fun <T> sideBySide(tasks: List<() -> T>): List<T> =
        Executors.newFixedThreadPool(THREADS).use { pool -> tasks.map { pool.submit<T> { it() } }.map { it.get() } }

    override fun told(languages: Map<ItemKey, String>, saidBy: String) {
        told += languages
        tellers += saidBy
    }

    private companion object {
        const val THREADS = 4
    }
}
