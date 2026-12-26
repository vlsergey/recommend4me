package io.github.vlsergey.recommend4me.worklist

import db.worklist.CappedFormula
import db.worklist.ConsumerPlacesGone
import db.worklist.ListDatesTyped
import db.worklist.ListFieldsSet
import db.worklist.ListPlacesGone
import db.worklist.PiecesKeyGone
import db.worklist.StageMarksRequired
import io.github.vlsergey.recommend4me.database.Databases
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
    private val databases: Databases,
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
                DuckDatabase(
                    "$it/list",
                    folder.type(it).resolve(FILE),
                    SCRIPT,
                    memory,
                    refused = false,
                    RENAMES,
                    listOf(
                        StageMarksRequired,
                        ListPlacesGone,
                        ConsumerPlacesGone,
                        ListDatesTyped,
                        PiecesKeyGone,
                        ListFieldsSet(databases.dictionaries.dsl),
                        CappedFormula,
                    ),
                )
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
         * The columns named anew: the stages of the tasks over the works named by what they do (owner, 2026-12-11:
         * "TEXTS is what? the indexing of the texts? Then more logical or technical words must be given"; "the others
         * too"), the column of when it did every item and the marks of each named with it — of a stage, `<name>_done`
         * and `mark|sweep|horizon:<name>:…`, of before [db.worklist.StageMarksRequired].
         */
        val RENAMES =
            mapOf(
                    // Of the items alone since 2026-12-16, by the dates of the sites' rows: their columns taken away
                    "VECTORS" to "TEXT_FIELD_ENCODING",
                    "CAST" to "CAST_NAME_ENCODING",
                    "SETS" to "SET_VECTOR_MAKING",
                    "FIELDS" to WorkStage.WORK_FIELD_FILLING.name,
                    "MANNERS" to WorkStage.WORK_MANNER_MAKING.name,
                    "PREDICTED" to WorkStage.WORK_PREDICTING.name,
                    // Of the items alone since 2026-12-16 too: the search by words of each source
                    "TEXTS" to "CONTENT_FULL_TEXT_INDEXING",
                )
                .map { (old, stage) -> stageRenamed(old, stage) } +
                // The kinds of data of a work named by whose they are and what of it (owner, 2026-12-14: "more normal
                // names, not of one word"): the column of the date of each, `<name>_at`; the date of the texts, apart
                // since then, is added empty ([WorkDatum.due])
                mapOf(
                        "DATA" to WorkDatum.ITEM_OTHER_FIELDS,
                        "CHAPTERS" to WorkDatum.ITEM_CHAPTER_TEXTS,
                        "REVIEWS" to WorkDatum.ITEM_REVIEWS,
                        "PICTURES" to WorkDatum.ITEM_PICTURE_ANALYSES,
                        "ANSWERS" to WorkDatum.USER_VALUE_ANSWERS,
                        "GRADES" to WorkDatum.USER_GRADES_AND_INTEREST,
                        "MEMBERS" to WorkDatum.WORK_ITEMS,
                        "GROUPS" to WorkDatum.WORK_AUTHORS_AND_SERIES,
                        "VECTORS" to WorkDatum.TEXT_FIELD_VECTORS,
                        "CAST" to WorkDatum.CAST_NAME_VECTORS,
                        "SETS" to WorkDatum.SET_VECTORS,
                        "FIELDS" to WorkDatum.MODEL_FIELD_VALUES,
                        "MANNERS" to WorkDatum.TEXT_MANNERS,
                    )
                    .map { (old, datum) ->
                        DuckRename("item", "${old.lowercase()}_at", "${datum.name.lowercase()}_at", emptyList())
                    }

        /** The stage named [old] before, [now] now: its column of the items' sweeps and its marks. */
        private fun stageRenamed(old: String, now: String): DuckRename {
            val marks = "^(mark|sweep|horizon):$old:"
            return DuckRename(
                "item",
                "${old.lowercase()}_done",
                "${now.lowercase()}_done",
                listOf(
                    "UPDATE list_mark SET name = regexp_replace(name, '$marks', '\\1:$now:') " +
                        "WHERE regexp_matches(name, '$marks')"
                ),
            )
        }

        /** The script the file is made by. */
        private const val SCRIPT = "worklist/store.sql"
    }
}
