package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.database.DuckDatabase
import io.github.vlsergey.recommend4me.database.DuckRename
import io.github.vlsergey.recommend4me.folder.DataFolder
import java.util.concurrent.ConcurrentHashMap
import org.springframework.beans.factory.DisposableBean
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component

/** The index of the list of every content type ([ListIndex]), in `<data-dir>/types/<type>/list.duckdb`. */
@Component
class ListIndexes(
    private val folder: DataFolder,
    /** The memory an index takes at most, as DuckDB names it ("1GB"): its own cache of the file's blocks. */
    @Value("\${recommend4me.list-index-memory:1GB}") private val memory: String,
) : DisposableBean {

    /** The open indexes — files, not data: a file is opened once and held, with its connection of the writing. */
    private val open = ConcurrentHashMap<String, Pair<DuckDatabase, ListIndex>>()

    /** The index of the content type [typeId]. */
    fun of(typeId: String): ListIndex = opened(typeId).second

    /** The file of the index of the content type [typeId]: what a query of the files reads. */
    fun store(typeId: String): DuckDatabase = opened(typeId).first

    private fun opened(typeId: String): Pair<DuckDatabase, ListIndex> =
        open.computeIfAbsent(typeId) {
            // Read by the computations of the facets too, as the index of Lucene was: no database of theirs
            val store =
                DuckDatabase("$it/list", folder.type(it).resolve(FILE), SCRIPT, memory, refused = false, RENAMES)
            store to ListIndex(store)
        }

    override fun destroy() =
        open.values.forEach { (store, index) ->
            index.close()
            store.close()
        }

    internal companion object {
        private const val FILE = "list.duckdb"

        /**
         * The columns named anew: the stage of the documents of the search by words, TEXTS, named by what it does
         * (owner, 2026-12-11: "TEXTS is what? the indexing of the texts? Then more logical or technical words must be
         * given"), its sweeps and marks with it.
         */
        val RENAMES =
            listOf(
                DuckRename(
                    "item",
                    "texts_done",
                    "content_full_text_indexing_done",
                    listOf(
                        "UPDATE list_mark SET name = regexp_replace(name, '$TEXTS_MARKS', " +
                            "'\\1:CONTENT_FULL_TEXT_INDEXING:') WHERE regexp_matches(name, '$TEXTS_MARKS')"
                    ),
                )
            )

        /** The marks of the stage named TEXTS before: of its sweeps, their horizons and its marks. */
        private const val TEXTS_MARKS = "^(mark|sweep|horizon):TEXTS:"

        /** The script the file is made by. */
        private const val SCRIPT = "worklist/store.sql"
    }
}
