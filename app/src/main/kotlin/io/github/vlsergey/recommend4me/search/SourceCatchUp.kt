package io.github.vlsergey.recommend4me.search

import io.github.vlsergey.recommend4me.background.Background
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.TypeStore
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(SourceCatchUp::class.java)

/**
 * THE WORKS WRITTEN SINCE THEY WERE INDEXED, BROUGHT INTO THE INDEX: of a turn ([WorkTexts.PORTION]), the documents of
 * every source's works made — read in a batch per source — and written into the index in one writing, committed once
 * (owner, 2026-12-11: "a commit is desirable one per batch"; of eight sources, eight commits and their syncs to the
 * disk were a second of a turn), each document made, stemmed and put in on a thread of its own, [THREADS] side by side
 * (owner: "every document can be processed apart, in parallel on 16 threads"): the works are those whose data changed
 * since, as their dates tell ([WorkTexts]); the language the plugin tells of each work's whole text answered on where
 * the document says another ([ToldLanguages]). Of the site's and the user's values alone: no refit of the models
 * touches the index of the search.
 */
internal class SourceCatchUp(
    private val documents: SearchDocuments,
    private val background: Background,
    private val languages: ToldLanguages,
) {
    /**
     * What the plugin is lent for the time of writing the [docs] of the [type]: the threads they are written on, and
     * the languages it tells of their works' texts, answered on ([ToldLanguages]).
     */
    private inner class Writing(private val type: TypeStore, private val docs: Map<ItemKey, SearchDocument>) :
        IndexWriting {
        override fun <T> sideBySide(tasks: List<() -> T>): List<T> = background.sideBySide(NAME, THREADS, tasks)

        override fun told(languages: Map<ItemKey, String>, saidBy: String) =
            this@SourceCatchUp.languages.answered(type, docs, languages, saidBy)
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
        provider.update(type.id, docs, gone, Writing(type, docs.associateBy { it.key }))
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
     * The documents of the works [ids] of [s] made side by side too, [THREADS] parts of them: each part's chapters read
     * and its values named in a batch of its own.
     */
    private fun madeSideBySide(s: SourceStore, ids: List<Long>): Map<ItemKey, SearchDocument> {
        val hierarchies = s.hierarchies()
        val parts = ids.chunked((ids.size + THREADS - 1) / THREADS)
        return background
            .sideBySide(
                NAME,
                THREADS,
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
