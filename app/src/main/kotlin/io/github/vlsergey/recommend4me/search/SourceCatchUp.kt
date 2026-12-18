package io.github.vlsergey.recommend4me.search

import io.github.vlsergey.recommend4me.background.Background
import io.github.vlsergey.recommend4me.database.Database
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.TypeStore
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(SourceCatchUp::class.java)

/** A turn reads only its own section, then commits all its documents together. */
internal class SourceCatchUp(
    private val documents: SearchDocuments,
    private val background: Background,
) {
    /** The threads the documents are written on, lent the plugin for the time of a writing. */
    private val threads =
        object : IndexWriting {
            override fun <T> sideBySide(tasks: List<() -> T>): List<T> = background.sideBySide(NAME, THREADS, tasks)
        }

    fun written(provider: SearchProvider, type: TypeStore, s: SourceStore, ids: List<Long>, section: SearchSection) {
        val started = System.currentTimeMillis()
        val parts = ids.chunked((ids.size + THREADS - 1) / THREADS)
        val docs =
            background
                .sideBySide(
                    NAME,
                    Database.PARALLEL_READERS,
                    parts.map { part -> { documents.indexed(s, part, section) } },
                )
                .flatten()
        val gone =
            if (docs.size == ids.size) emptyList()
            else {
                val read = docs.mapTo(HashSet()) { it.key.id }
                ids.filter { it !in read }.map { ItemKey(s.id, it) }
            }
        val made = System.currentTimeMillis()
        provider.update(type.id, docs, gone, threads)
        log.info(
            "{}: {} {} documents, read in {} ms, written in {} ms",
            s.id,
            docs.size,
            section,
            made - started,
            System.currentTimeMillis() - made,
        )
    }

    private companion object {
        /** The threads a writing's documents are stemmed and put in on (owner, 2026-12-11: "on 16 threads"). */
        const val THREADS = 16

        /** The name of those threads. */
        const val NAME = "search-documents"
    }
}
