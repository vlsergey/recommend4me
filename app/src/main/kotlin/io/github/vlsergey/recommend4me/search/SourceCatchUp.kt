package io.github.vlsergey.recommend4me.search

import io.github.vlsergey.recommend4me.background.Background
import io.github.vlsergey.recommend4me.database.Database
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.TypeStore
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(SourceCatchUp::class.java)

/**
 * THE WORKS WRITTEN SINCE THEY WERE INDEXED, BROUGHT INTO THE INDEX: of a turn ([WorkTexts.PORTION]), the documents of
 * every source's works made — read in a batch per source — and written into the index in one writing, committed once
 * (owner, 2026-12-11: "a commit is desirable one per batch"; of eight sources, eight commits and their syncs to the
 * disk were a second of a turn), each document stemmed and put in on a thread of its own, [THREADS] side by side
 * (owner: "every document can be processed apart, in parallel on 16 threads"): the works are those whose data changed
 * since, as their dates tell ([WorkTexts]). Of the site's and the user's values alone: no refit of the models touches
 * the index of the search.
 */
internal class SourceCatchUp(
    private val documents: SearchDocuments,
    private val background: Background,
) {
    /** The threads the documents are written on, lent the plugin for the time of a writing. */
    private val threads =
        object : IndexWriting {
            override fun <T> sideBySide(tasks: List<() -> T>): List<T> = background.sideBySide(NAME, THREADS, tasks)
        }

    /** The works [keys] of the sources of the [type] brought into its index of the search; how many were written. */
    fun written(provider: SearchProvider, type: TypeStore, keys: List<ItemKey>): Int {
        val started = System.currentTimeMillis()
        val docs = ArrayList<SearchDocument>()
        // A work of no item any more: taken out
        val gone = ArrayList<ItemKey>()
        keys
            .groupBy { it.source }
            .forEach { (source, ofSource) ->
                val s = type.source(source) ?: return@forEach
                val made = madeSideBySide(s, ofSource.map { it.id })
                docs += made.values
                gone += ofSource.filter { it !in made }
            }
        // Where the time goes, told in the log: the documents made, then written
        val made = System.currentTimeMillis()
        provider.update(type.id, docs, gone, threads)
        log.info(
            "{}: {} works brought into the index of the search in {} ms: the documents made {}, written {}",
            type.id,
            keys.size,
            System.currentTimeMillis() - started,
            made - started,
            System.currentTimeMillis() - made,
        )
        return docs.size
    }

    /**
     * Split [ids] into the same small batches for chapters and value names. The readers share the connection pool of
     * the dictionaries, so fewer may run at once than during stemming and writing.
     */
    private fun madeSideBySide(s: SourceStore, ids: List<Long>): Map<ItemKey, SearchDocument> {
        val hierarchies = s.hierarchies()
        val parts = ids.chunked((ids.size + THREADS - 1) / THREADS)
        return background
            .sideBySide(
                NAME,
                Database.PARALLEL_READERS,
                parts.map { part -> { documents.documents(s, part, models = false, hierarchies = hierarchies) } },
            )
            .fold(emptyMap()) { all, some -> all + some }
    }

    private companion object {
        /** The threads a writing's documents are stemmed and put in on (owner, 2026-12-11: "on 16 threads"). */
        const val THREADS = 16

        /** The name of those threads. */
        const val NAME = "search-documents"
    }
}
