package io.github.vlsergey.recommend4me.task

import io.github.vlsergey.recommend4me.api.model.TaskKind
import io.github.vlsergey.recommend4me.database.WholeReads

/**
 * HOW A KIND OF WORK OF THE QUEUE FINDS WHAT IT IS TO DO (owner, 2026-11-27: "every task that has inputs remembers the
 * date of the inputs it was run for, and the works — the next portion — are chosen by that date"; "do it at the level
 * of the framework of the tasks, to fix such behaviour"). An optional anchor records a position within eligible rows.
 * Two take it by dates or by what lacks of the rows themselves ([KeyedKind]), three read everything ([WholeKind]).
 */
enum class TaskInput {
    /**
     * A stage of the tasks over the works: the works whose dated data changed since it did them
     * ([io.github.vlsergey.recommend4me.worklist.StagePortions]).
     */
    STAGE,

    /**
     * What lacks, chosen in the database by a condition of the rows themselves — the tags of no vector, the universes
     * of no name shown, the chapters encoded before their texts changed, the texts, the casts and the sets of a site's
     * items made before they changed, the items written to the list before they changed, the authors' and the series'
     * manners made before their works changed, the fandoms' names encoded before they changed — never every row read to
     * find it.
     */
    MISSING,

    /** A model fitted on everything it learns of: whole by its meaning. */
    FIT,

    /** What the user asked of everything: a search or a comparison over every work. */
    ASKED,

    /**
     * Reads everything to find what changed — to be made one of the above, one kind after another, and gone from here
     * (owner, 2026-11-27).
     */
    WHOLE,
}

/**
 * WHAT A KIND OF WORK IS OF, ITS ONE ROW OF THE QUEUE A WORK OF IT (owner, 2026-12-16: "for every task there must be
 * exactly one row — either with the type or with the source"): common to every work and site, of a content type, or of
 * a source. A work of another than its kind's fails as it is named ([Task]); [value] is the row's `scope`.
 */
enum class TaskScope(val value: String) {
    COMMON("common"),
    TYPE("type"),
    SOURCE("source"),
}

/**
 * A KIND OF WORK OF THE QUEUE, OF HOW IT FINDS WHAT IT IS TO DO — IN ITS TYPE —, AND WHAT IT IS OF ([scope]) (owner,
 * 2026-11-28: "the rule must be in the interfaces: not only that it cannot be run wrong, but that the code cannot even
 * be written wrong"). Every kind is one of the values below, made here alone: a work of a [KeyedKind] is given nothing
 * to read a whole table with, its body takes no argument; a work of a [WholeKind] is given [WholeReads], the one thing
 * every reading of a whole table asks for. A kind's [input] is changed here, in the review of this file, never at the
 * place that plans it.
 */
sealed class QueueKind(val what: TaskKind, private val input: TaskInput, val scope: TaskScope) {
    internal val inPortions: Boolean
        get() = input == TaskInput.STAGE

    override fun toString() = what.value

    companion object {
        /** Every kind of work of the queue; a [TaskKind] of none fails the tests. */
        val every: List<QueueKind>
            get() = KeyedKind.every + WholeKind.every

        /** The kind of the work [what], as the records keep it by its name. */
        fun of(what: TaskKind): QueueKind = every.first { it.what == what }
    }
}

/** A KIND OF WORK TAKING WHAT IT IS TO DO BY DATES: it reads no table whole, nothing given to it can. */
class KeyedKind private constructor(what: TaskKind, input: TaskInput, scope: TaskScope) :
    QueueKind(what, input, scope) {
    companion object {
        private val made = ArrayList<KeyedKind>()

        private fun stage(what: TaskKind) = KeyedKind(what, TaskInput.STAGE, TaskScope.TYPE).also(made::add)

        private fun missing(what: TaskKind, scope: TaskScope) =
            KeyedKind(what, TaskInput.MISSING, scope).also(made::add)

        @JvmField val ENCODE_SITE_ITEM_TEXTS = missing(TaskKind.ENCODE_SITE_ITEM_TEXTS, TaskScope.SOURCE)
        @JvmField val ENCODE_SITE_ITEM_CASTS = missing(TaskKind.ENCODE_SITE_ITEM_CASTS, TaskScope.SOURCE)
        @JvmField val MAKE_SITE_ITEM_SET_VECTORS = missing(TaskKind.MAKE_SITE_ITEM_SET_VECTORS, TaskScope.SOURCE)
        @JvmField val FILL_WORK_FIELDS = stage(TaskKind.FILL_WORK_FIELDS)
        @JvmField val PREDICT_WORKS = stage(TaskKind.PREDICT_WORKS)
        @JvmField val PREDICT_WORKS_BY_GRADE = stage(TaskKind.PREDICT_WORKS_BY_GRADE)
        @JvmField val PREDICT_WORKS_BY_INTEREST = stage(TaskKind.PREDICT_WORKS_BY_INTEREST)
        @JvmField val INDEX_SITE_FIELDS = missing(TaskKind.INDEX_SITE_FIELDS, TaskScope.SOURCE)
        @JvmField val INDEX_CHAPTER_TEXTS = missing(TaskKind.INDEX_CHAPTER_TEXTS, TaskScope.SOURCE)
        @JvmField val MAKE_WORK_MANNERS = stage(TaskKind.MAKE_WORK_MANNERS)
        @JvmField val COUNT_FANDOM_WORKS = missing(TaskKind.COUNT_FANDOM_WORKS, TaskScope.COMMON)
        @JvmField val ANALYSE_SITE_ITEM_PICTURES = missing(TaskKind.ANALYSE_SITE_ITEM_PICTURES, TaskScope.SOURCE)
        @JvmField val REMOVE_SITE_ITEMS = missing(TaskKind.REMOVE_SITE_ITEMS, TaskScope.SOURCE)
        @JvmField val REMOVE_SITE_ITEM_TEXTS = missing(TaskKind.REMOVE_SITE_ITEM_TEXTS, TaskScope.SOURCE)
        @JvmField val KEEP_OUT_WORKS = missing(TaskKind.KEEP_OUT_WORKS, TaskScope.COMMON)
        @JvmField val RENAME_FANDOMS = missing(TaskKind.RENAME_FANDOMS, TaskScope.COMMON)
        @JvmField val RELATE_TAGS_BY_SITES = missing(TaskKind.RELATE_TAGS_BY_SITES, TaskScope.SOURCE)
        @JvmField val ERASE_DIFFERENT_IN_SERIES = missing(TaskKind.ERASE_DIFFERENT_IN_SERIES, TaskScope.COMMON)
        @JvmField val KEY_NAMED_VALUES = missing(TaskKind.KEY_NAMED_VALUES, TaskScope.SOURCE)
        @JvmField val NAME_FANDOMS = missing(TaskKind.NAME_FANDOMS, TaskScope.COMMON)
        @JvmField val ENCODE_TAG_NAMES = missing(TaskKind.ENCODE_TAG_NAMES, TaskScope.COMMON)
        @JvmField val DROP_OTHER_ENCODER_VECTORS = missing(TaskKind.DROP_OTHER_ENCODER_VECTORS, TaskScope.SOURCE)
        @JvmField val ENCODE_SITE_ITEM_CHAPTERS = missing(TaskKind.ENCODE_SITE_ITEM_CHAPTERS, TaskScope.SOURCE)
        @JvmField val WRITE_LIST_INDEX = missing(TaskKind.WRITE_LIST_INDEX, TaskScope.SOURCE)
        @JvmField val RELIST_CHANGED_WORKS = missing(TaskKind.RELIST_CHANGED_WORKS, TaskScope.TYPE)
        @JvmField val APPLY_DICTIONARY_CHANGES = missing(TaskKind.APPLY_DICTIONARY_CHANGES, TaskScope.COMMON)
        @JvmField val MAKE_AUTHOR_MANNERS = missing(TaskKind.MAKE_AUTHOR_MANNERS, TaskScope.COMMON)
        @JvmField val MAKE_SERIES_MANNERS = missing(TaskKind.MAKE_SERIES_MANNERS, TaskScope.TYPE)
        @JvmField val ENCODE_FANDOM_NAMES = missing(TaskKind.ENCODE_FANDOM_NAMES, TaskScope.SOURCE)

        val every: List<KeyedKind>
            get() = made
    }
}

/**
 * A KIND OF WORK READING EVERYTHING: a model fitted, what the user asked of everything, and — till converted — what
 * reads everything to find what changed. Its body is given [WholeReads].
 */
class WholeKind private constructor(what: TaskKind, input: TaskInput, scope: TaskScope) :
    QueueKind(what, input, scope) {
    companion object {
        private val made = ArrayList<WholeKind>()

        private fun fit(what: TaskKind, scope: TaskScope) = WholeKind(what, TaskInput.FIT, scope).also(made::add)

        private fun asked(what: TaskKind, scope: TaskScope) = WholeKind(what, TaskInput.ASKED, scope).also(made::add)

        private fun whole(what: TaskKind, scope: TaskScope) = WholeKind(what, TaskInput.WHOLE, scope).also(made::add)

        @JvmField val FIT_FIELD_MODELS = fit(TaskKind.FIT_FIELD_MODELS, TaskScope.TYPE)
        @JvmField val FIT_GRADE_MODELS = fit(TaskKind.FIT_GRADE_MODELS, TaskScope.TYPE)
        @JvmField val FIT_DUPLICATE_MODEL = fit(TaskKind.FIT_DUPLICATE_MODEL, TaskScope.TYPE)
        @JvmField val FIT_FANDOM_LIKENESS = fit(TaskKind.FIT_FANDOM_LIKENESS, TaskScope.COMMON)
        @JvmField val FIT_TAG_TEXT_MODEL = fit(TaskKind.FIT_TAG_TEXT_MODEL, TaskScope.COMMON)
        @JvmField val FIT_SEARCH_WEIGHTS = fit(TaskKind.FIT_SEARCH_WEIGHTS, TaskScope.TYPE)
        @JvmField val FIT_HELD_OUT_MODEL = fit(TaskKind.FIT_HELD_OUT_MODEL, TaskScope.SOURCE)
        @JvmField val MAKE_LANGUAGE_TOPS = fit(TaskKind.MAKE_LANGUAGE_TOPS, TaskScope.TYPE)
        @JvmField val MEASURE_WORK_SIZES = fit(TaskKind.MEASURE_WORK_SIZES, TaskScope.TYPE)
        @JvmField val MEASURE_PART_WORTH = fit(TaskKind.MEASURE_PART_WORTH, TaskScope.TYPE)
        @JvmField val WEIGH_PARTS = fit(TaskKind.WEIGH_PARTS, TaskScope.TYPE)
        @JvmField val SEARCH_FIELD_MODEL_ANEW = asked(TaskKind.SEARCH_FIELD_MODEL_ANEW, TaskScope.SOURCE)
        @JvmField val COMPARE_FIELD_METHODS = asked(TaskKind.COMPARE_FIELD_METHODS, TaskScope.SOURCE)
        @JvmField val COMPARE_GRADE_SCORERS = asked(TaskKind.COMPARE_GRADE_SCORERS, TaskScope.TYPE)
        @JvmField val COMPARE_INTEREST_SCORERS = asked(TaskKind.COMPARE_INTEREST_SCORERS, TaskScope.TYPE)
        @JvmField val COMPARE_FANDOM_WAYS = asked(TaskKind.COMPARE_FANDOM_WAYS, TaskScope.TYPE)
        @JvmField val COMPARE_PAIR_METHODS = asked(TaskKind.COMPARE_PAIR_METHODS, TaskScope.TYPE)
        @JvmField val COMPARE_AUTHOR_PAIR_METHODS = asked(TaskKind.COMPARE_AUTHOR_PAIR_METHODS, TaskScope.TYPE)
        @JvmField val SEARCH_DUPLICATES = asked(TaskKind.SEARCH_DUPLICATES, TaskScope.TYPE)
        @JvmField val SEARCH_AUTHOR_DUPLICATES = asked(TaskKind.SEARCH_AUTHOR_DUPLICATES, TaskScope.TYPE)
        @JvmField val CLEAN_CAPTURED_PAGES = whole(TaskKind.CLEAN_CAPTURED_PAGES, TaskScope.SOURCE)
        @JvmField val LET_GO_UNUSED_FANDOMS = whole(TaskKind.LET_GO_UNUSED_FANDOMS, TaskScope.COMMON)

        @JvmField val NAME_TAGS = whole(TaskKind.NAME_TAGS, TaskScope.COMMON)

        val every: List<WholeKind>
            get() = made
    }
}
