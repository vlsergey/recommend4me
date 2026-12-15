package io.github.vlsergey.recommend4me.task

import io.github.vlsergey.recommend4me.api.model.TaskKind
import io.github.vlsergey.recommend4me.database.WholeReads

/**
 * HOW A KIND OF WORK OF THE QUEUE FINDS WHAT IT IS TO DO (owner, 2026-11-27: "every task that has inputs remembers the
 * date of the inputs it was run for, and the works — the next portion — are chosen by that date"; "do it at the level
 * of the framework of the tasks, to fix such behaviour"). Four take it by dates, by keys or by what lacks
 * ([KeyedKind]), three read everything ([WholeKind]).
 */
enum class TaskInput {
    /**
     * A stage of the tasks over the works: the works whose dated data changed since it did them
     * ([io.github.vlsergey.recommend4me.worklist.StagePortions]).
     */
    STAGE,

    /**
     * A consumer of the changes in their order: what changed after where it stands, by the date and the key, a portion
     * at a time ([io.github.vlsergey.recommend4me.manner.GroupMannerChanges]).
     */
    CHANGES,

    /** The keys kept with it as it was planned ([Tasks.keys]), or the one item or source its task names. */
    KEYS,

    /**
     * What lacks, chosen in the database by a condition of the rows themselves — the tags of no vector, the universes
     * of no name shown, the chapters encoded before their texts changed, the items written to the list before they
     * changed — never every row read to find it.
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
 * A KIND OF WORK OF THE QUEUE, OF HOW IT FINDS WHAT IT IS TO DO — IN ITS TYPE (owner, 2026-11-28: "the rule must be in
 * the interfaces: not only that it cannot be run wrong, but that the code cannot even be written wrong"). Every kind is
 * one of the values below, made here alone: a work of a [KeyedKind] is given nothing to read a whole table with, its
 * body takes no argument; a work of a [WholeKind] is given [WholeReads], the one thing every reading of a whole table
 * asks for. A kind's [input] is changed here, in the review of this file, never at the place that plans it.
 */
sealed class QueueKind(val what: TaskKind, private val input: TaskInput) {
    override fun toString() = what.value

    companion object {
        /** Every kind of work of the queue; a [TaskKind] of none fails the tests. */
        val every: List<QueueKind>
            get() = KeyedKind.every + WholeKind.every

        /** The kind of the work [what], as the records keep it by its name. */
        fun of(what: TaskKind): QueueKind = every.first { it.what == what }
    }
}

/** A KIND OF WORK TAKING WHAT IT IS TO DO BY DATES OR BY KEYS: it reads no table whole, nothing given to it can. */
class KeyedKind private constructor(what: TaskKind, input: TaskInput) : QueueKind(what, input) {
    companion object {
        private val made = ArrayList<KeyedKind>()

        private fun stage(what: TaskKind) = KeyedKind(what, TaskInput.STAGE).also(made::add)

        private fun changes(what: TaskKind) = KeyedKind(what, TaskInput.CHANGES).also(made::add)

        private fun keys(what: TaskKind) = KeyedKind(what, TaskInput.KEYS).also(made::add)

        private fun missing(what: TaskKind) = KeyedKind(what, TaskInput.MISSING).also(made::add)

        @JvmField val ENCODE_SITE_ITEM_TEXTS = stage(TaskKind.ENCODE_SITE_ITEM_TEXTS)
        @JvmField val ENCODE_SITE_ITEM_CASTS = stage(TaskKind.ENCODE_SITE_ITEM_CASTS)
        @JvmField val MAKE_SITE_ITEM_SET_VECTORS = stage(TaskKind.MAKE_SITE_ITEM_SET_VECTORS)
        @JvmField val FILL_WORK_FIELDS = stage(TaskKind.FILL_WORK_FIELDS)
        @JvmField val PREDICT_WORKS = stage(TaskKind.PREDICT_WORKS)
        @JvmField val INDEX_WORK_TEXTS = stage(TaskKind.INDEX_WORK_TEXTS)
        @JvmField val MAKE_WORK_MANNERS = stage(TaskKind.MAKE_WORK_MANNERS)
        @JvmField val MAKE_GROUP_MANNERS = changes(TaskKind.MAKE_GROUP_MANNERS)
        @JvmField val ENCODE_FANDOM_NAMES = changes(TaskKind.ENCODE_FANDOM_NAMES)
        @JvmField val COUNT_FANDOM_WORKS = keys(TaskKind.COUNT_FANDOM_WORKS)
        @JvmField val ANALYSE_SITE_ITEM_PICTURES = keys(TaskKind.ANALYSE_SITE_ITEM_PICTURES)
        @JvmField val REMOVE_SITE_ITEMS = keys(TaskKind.REMOVE_SITE_ITEMS)
        @JvmField val REMOVE_SITE_ITEM_TEXTS = keys(TaskKind.REMOVE_SITE_ITEM_TEXTS)
        @JvmField val KEEP_OUT_WORKS = keys(TaskKind.KEEP_OUT_WORKS)
        @JvmField val RENAME_FANDOMS = keys(TaskKind.RENAME_FANDOMS)
        @JvmField val RELATE_TAGS_BY_SITES = keys(TaskKind.RELATE_TAGS_BY_SITES)
        @JvmField val ERASE_DIFFERENT_IN_SERIES = keys(TaskKind.ERASE_DIFFERENT_IN_SERIES)
        @JvmField val KEY_NAMED_VALUES = keys(TaskKind.KEY_NAMED_VALUES)
        @JvmField val NAME_FANDOMS = missing(TaskKind.NAME_FANDOMS)
        @JvmField val ENCODE_TAG_NAMES = missing(TaskKind.ENCODE_TAG_NAMES)
        @JvmField val DROP_OTHER_ENCODER_VECTORS = missing(TaskKind.DROP_OTHER_ENCODER_VECTORS)
        @JvmField val ENCODE_SITE_ITEM_CHAPTERS = missing(TaskKind.ENCODE_SITE_ITEM_CHAPTERS)
        @JvmField val WRITE_LIST_INDEX = missing(TaskKind.WRITE_LIST_INDEX)
        @JvmField val RELIST_CHANGED_WORKS = missing(TaskKind.RELIST_CHANGED_WORKS)
        @JvmField val APPLY_DICTIONARY_CHANGES = missing(TaskKind.APPLY_DICTIONARY_CHANGES)

        val every: List<KeyedKind>
            get() = made
    }
}

/**
 * A KIND OF WORK READING EVERYTHING: a model fitted, what the user asked of everything, and — till converted — what
 * reads everything to find what changed. Its body is given [WholeReads].
 */
class WholeKind private constructor(what: TaskKind, input: TaskInput) : QueueKind(what, input) {
    companion object {
        private val made = ArrayList<WholeKind>()

        private fun fit(what: TaskKind) = WholeKind(what, TaskInput.FIT).also(made::add)

        private fun asked(what: TaskKind) = WholeKind(what, TaskInput.ASKED).also(made::add)

        private fun whole(what: TaskKind) = WholeKind(what, TaskInput.WHOLE).also(made::add)

        @JvmField val FIT_FIELD_MODELS = fit(TaskKind.FIT_FIELD_MODELS)
        @JvmField val FIT_GRADE_MODELS = fit(TaskKind.FIT_GRADE_MODELS)
        @JvmField val FIT_DUPLICATE_MODEL = fit(TaskKind.FIT_DUPLICATE_MODEL)
        @JvmField val FIT_FANDOM_LIKENESS = fit(TaskKind.FIT_FANDOM_LIKENESS)
        @JvmField val FIT_TAG_TEXT_MODEL = fit(TaskKind.FIT_TAG_TEXT_MODEL)
        @JvmField val FIT_SEARCH_WEIGHTS = fit(TaskKind.FIT_SEARCH_WEIGHTS)
        @JvmField val FIT_FULL_TEXT_CENTRE = fit(TaskKind.FIT_FULL_TEXT_CENTRE)
        @JvmField val FIT_PIECE_PROJECTION = fit(TaskKind.FIT_PIECE_PROJECTION)
        @JvmField val FIT_SET_DIRECTIONS = fit(TaskKind.FIT_SET_DIRECTIONS)
        @JvmField val FIT_HELD_OUT_MODEL = fit(TaskKind.FIT_HELD_OUT_MODEL)
        @JvmField val MAKE_LANGUAGE_TOPS = fit(TaskKind.MAKE_LANGUAGE_TOPS)
        @JvmField val MEASURE_WORK_SIZES = fit(TaskKind.MEASURE_WORK_SIZES)
        @JvmField val READ_SCORER_INPUT = fit(TaskKind.READ_SCORER_INPUT)
        @JvmField val MEASURE_PART_WORTH = fit(TaskKind.MEASURE_PART_WORTH)
        @JvmField val WEIGH_PARTS = fit(TaskKind.WEIGH_PARTS)
        @JvmField val SEARCH_FIELD_MODEL_ANEW = asked(TaskKind.SEARCH_FIELD_MODEL_ANEW)
        @JvmField val COMPARE_FIELD_METHODS = asked(TaskKind.COMPARE_FIELD_METHODS)
        @JvmField val COMPARE_GRADE_SCORERS = asked(TaskKind.COMPARE_GRADE_SCORERS)
        @JvmField val COMPARE_INTEREST_SCORERS = asked(TaskKind.COMPARE_INTEREST_SCORERS)
        @JvmField val COMPARE_FANDOM_WAYS = asked(TaskKind.COMPARE_FANDOM_WAYS)
        @JvmField val COMPARE_PAIR_METHODS = asked(TaskKind.COMPARE_PAIR_METHODS)
        @JvmField val COMPARE_AUTHOR_PAIR_METHODS = asked(TaskKind.COMPARE_AUTHOR_PAIR_METHODS)
        @JvmField val SEARCH_DUPLICATES = asked(TaskKind.SEARCH_DUPLICATES)
        @JvmField val SEARCH_AUTHOR_DUPLICATES = asked(TaskKind.SEARCH_AUTHOR_DUPLICATES)
        @JvmField val LET_GO_UNUSED_FANDOMS = whole(TaskKind.LET_GO_UNUSED_FANDOMS)

        @JvmField val NAME_TAGS = whole(TaskKind.NAME_TAGS)
        @JvmField val COUNT_TAGS = whole(TaskKind.COUNT_TAGS)

        val every: List<WholeKind>
            get() = made
    }
}
