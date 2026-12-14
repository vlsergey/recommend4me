package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.api.model.WorkScope
import io.github.vlsergey.recommend4me.database.worklist.tables.references.ITEM
import io.github.vlsergey.recommend4me.item.ItemKey
import org.jooq.Field
import org.jooq.impl.DSL

/**
 * WHAT A WORK IS MADE OF, AS THE STAGES OF THE TASKS OVER THE WORKS READ IT (owner, 2026-11-21: "a normal, finished
 * solution without hacks, with a self-evident decomposition of dependencies"): every kind of data of a work has the
 * date it last changed in its row of the index of the list ([column]) — of the [outer] ones the date their writes keep
 * with the rows of the databases, brought into the document as it is written ([ListRows]); of the others the date the
 * stage that makes them gave them, where they came out other than they were ([WorkStage.output]). A stage reads kinds
 * of data, never fields: nothing here tells which field reads which dictionary. Each is named by whose it is and what
 * of it (owner, 2026-12-14: "more normal names, not of one word"; "DATA / ANSWERS, I cannot remember which is which").
 */
enum class WorkDatum(val outer: Boolean) {
    /**
     * The texts of the item's own fields — its title, its description, the line of its characters… —, as the site gives
     * them and as the user corrected them: what their vectors are encoded of (owner, 2026-12-14: "split the date into
     * the date of the text fields and the date of the other fields": an answer on any value, a language told of 1.4
     * million works, set the text encoding to look at every one of them again, and it encoded nothing).
     */
    ITEM_TEXT_FIELDS(true),
    /**
     * What the site says of the item other than its texts — its head, values, numbers — and what the dictionaries draft
     * of it.
     */
    ITEM_OTHER_FIELDS(true),
    /** The texts of its chapters. */
    ITEM_CHAPTER_TEXTS(true),
    /** The reviews of it. */
    ITEM_REVIEWS(true),
    /** Its pictures analysed. */
    ITEM_PICTURE_ANALYSES(true),
    /** The user's word on the values of the facets of its work: confirmed, taken away, added, "no other". */
    USER_VALUE_ANSWERS(true),
    /** The user's grade and mark of interest of its work. */
    USER_GRADES_AND_INTEREST(true),
    /** Which items its work is of. */
    WORK_ITEMS(true),
    /**
     * Which normalized authors and series its work is of and which works those hold, by the user's word: authors merged
     * or taken apart, works put in a series or out of it, a work of theirs removed.
     */
    WORK_AUTHORS_AND_SERIES(true),
    /** The vectors of the item's text fields. */
    TEXT_FIELD_VECTORS(false),
    /** The vectors of the windows of its chapters. */
    CHAPTER_WINDOW_VECTORS(false),
    /** The vectors of the names of its cast. */
    CAST_NAME_VECTORS(false),
    /** The vectors of its sets: its chapters', reviews', screenshots'. */
    SET_VECTORS(false),
    /** The values the models of the fields give it. */
    MODEL_FIELD_VALUES(false),
    /** The manners of the texts of its work, of its authors' and of its series' works. */
    TEXT_MANNERS(false);

    /** The column of the row of an item of the date the data last changed, milliseconds. */
    val column: Field<Long?> = ITEM.columnOf("${name.lowercase()}_at")

    /**
     * The date the stages take an item by: its [column] — of the texts of a row the index wrote before it kept their
     * date apart (2026-12-14), the date of the other fields, which the texts' was then: the item's texts are dated so
     * in its database ([io.github.vlsergey.recommend4me.item.ItemChanges]), and the row is written with it as the item
     * next changes.
     */
    val due: Field<Long?>
        get() = if (this == ITEM_TEXT_FIELDS) DSL.coalesce(column, ITEM_OTHER_FIELDS.column) else column
}

/**
 * A STAGE OF THE TASKS OVER THE WORKS (docs/computations.md, 9–11): what it [reads], the stages it waits for ([after] —
 * none of its works is taken before they did every change it reads up to the same date), what it makes ([output]), and
 * the column of an item's row telling the sweep that last did it ([column]: what a sweep passes over once done). Each
 * stage keeps of every source and scope the date it did every change up to ([StageSweeps]).
 */
enum class WorkStage(
    val reads: List<WorkDatum>,
    val after: List<WorkStage>,
    val output: WorkDatum?,
    /** The reason the stages after it are planned for as it filled its works. */
    private val reason: String,
) {
    // Of the texts alone: an answer on a value, or a value of the site, changes no text it encodes
    TEXT_FIELD_ENCODING(
        listOf(WorkDatum.ITEM_TEXT_FIELDS),
        emptyList(),
        WorkDatum.TEXT_FIELD_VECTORS,
        "texts",
    ),
    CHAPTER_WINDOW_ENCODING(
        listOf(WorkDatum.ITEM_CHAPTER_TEXTS),
        emptyList(),
        WorkDatum.CHAPTER_WINDOW_VECTORS,
        "parts",
    ),
    // The names of the cast: of its values, and of the line of its characters among its texts
    CAST_NAME_ENCODING(
        listOf(WorkDatum.ITEM_TEXT_FIELDS, WorkDatum.ITEM_OTHER_FIELDS),
        emptyList(),
        WorkDatum.CAST_NAME_VECTORS,
        "castNames",
    ),
    SET_VECTOR_MAKING(
        listOf(WorkDatum.CHAPTER_WINDOW_VECTORS, WorkDatum.ITEM_REVIEWS, WorkDatum.ITEM_PICTURE_ANALYSES),
        listOf(CHAPTER_WINDOW_ENCODING),
        WorkDatum.SET_VECTORS,
        "setVectors",
    ),
    WORK_FIELD_FILLING(
        listOf(
            WorkDatum.ITEM_TEXT_FIELDS,
            WorkDatum.ITEM_OTHER_FIELDS,
            WorkDatum.USER_VALUE_ANSWERS,
            WorkDatum.TEXT_FIELD_VECTORS,
            WorkDatum.ITEM_PICTURE_ANALYSES,
            WorkDatum.SET_VECTORS,
            WorkDatum.CAST_NAME_VECTORS,
        ),
        listOf(TEXT_FIELD_ENCODING, SET_VECTOR_MAKING, CAST_NAME_ENCODING),
        WorkDatum.MODEL_FIELD_VALUES,
        "fields",
    ),
    // The manners of the texts: of the work's own items, of its authors' and its series' works
    WORK_MANNER_MAKING(
        // The language of the work too: the site's, the user's word, the model's kept
        listOf(
            WorkDatum.ITEM_TEXT_FIELDS,
            WorkDatum.ITEM_OTHER_FIELDS,
            WorkDatum.ITEM_CHAPTER_TEXTS,
            WorkDatum.WORK_ITEMS,
            WorkDatum.USER_VALUE_ANSWERS,
            WorkDatum.MODEL_FIELD_VALUES,
        ),
        emptyList(),
        WorkDatum.TEXT_MANNERS,
        "manner",
    ),
    WORK_PREDICTING(
        listOf(
            WorkDatum.ITEM_TEXT_FIELDS,
            WorkDatum.ITEM_OTHER_FIELDS,
            WorkDatum.USER_VALUE_ANSWERS,
            WorkDatum.USER_GRADES_AND_INTEREST,
            WorkDatum.WORK_ITEMS,
            WorkDatum.MODEL_FIELD_VALUES,
            WorkDatum.TEXT_FIELD_VECTORS,
            WorkDatum.ITEM_PICTURE_ANALYSES,
            WorkDatum.SET_VECTORS,
            WorkDatum.TEXT_MANNERS,
            WorkDatum.WORK_AUTHORS_AND_SERIES,
        ),
        listOf(WORK_FIELD_FILLING, WORK_MANNER_MAKING),
        null,
        "predicted",
    ),
    // The documents of the search by words, every text of the work's content in them: what is searched by meaning, the
    // windows' full-text vectors, is not in them
    CONTENT_FULL_TEXT_INDEXING(
        listOf(
            WorkDatum.ITEM_TEXT_FIELDS,
            WorkDatum.ITEM_OTHER_FIELDS,
            WorkDatum.USER_VALUE_ANSWERS,
            WorkDatum.ITEM_CHAPTER_TEXTS,
        ),
        emptyList(),
        null,
        "texts",
    );

    /** The column of the row of an item of the sweep of the stage that last did it, milliseconds; none of never. */
    val column: Field<Long?> = ITEM.columnOf("${name.lowercase()}_done")

    companion object {
        /**
         * The stages what [changed] reaches: those reading it, and those reading what a stage reached makes — the
         * windows of the chapters changed reach the sets, the sets the fields, the fields the expectations.
         */
        fun reached(changed: Collection<WorkDatum>): Set<WorkStage> {
            val reached = HashSet<WorkStage>()
            val data = changed.toHashSet()
            var grown = true
            while (grown) {
                val more = entries.filter { it !in reached && it.reads.any { datum -> datum in data } }
                more.forEach { stage -> stage.output?.let { data += it } }
                grown = reached.addAll(more)
            }
            return reached
        }
    }
}

/**
 * Of an item, the sweep of every stage that last did it ([WorkStage.column]: the date the sweep began, milliseconds;
 * none of never): what a sweep passes over once done of it, carried as the item's row is written anew.
 */
class WorkStages(private val at: Map<WorkStage, Long>) {
    /** The sweep of the [stage] that last did the item; nought of none. */
    operator fun get(stage: WorkStage): Long = at[stage] ?: 0L

    companion object {
        /** Of no stage done. */
        val NONE = WorkStages(emptyMap())
    }
}

/**
 * Of the items [keys] of the [index], those the user marked their works of or rated ([WorkScope.MARKED]): what the
 * models of the grades learn of — a feature of another work changed trains them nothing.
 */
fun markedAmong(index: ListIndex, keys: Collection<ItemKey>): Set<ItemKey> =
    if (keys.isEmpty()) emptySet()
    else
        index.written { db ->
            ListAmong.of(db, keys.map { it.toString() }) {
                    db.select(ITEM.ITEM_KEY).from(ITEM).where(ListIndex.AMONG, ITEM.MARKED.eq(true)).fetch {
                        ItemKey.parse(it.value1()!!)
                    }
                }
                .toSet()
        }

/** The items [keys] of the [index] done of the [stage] by the sweep begun [at] — in place, an item of no row left. */
fun WorkStage.done(index: ListIndex, keys: Collection<ItemKey>, at: Long) = index.set(column, keys.associateWith { at })

/** The column of the table of the items of the [name]: of the script of the store, else no column of it at all. */
private fun io.github.vlsergey.recommend4me.database.worklist.tables.Item.columnOf(name: String): Field<Long?> =
    @Suppress("UNCHECKED_CAST") (field(name.uppercase()) as Field<Long?>?)
        ?: error("No column $name of the list's items")
