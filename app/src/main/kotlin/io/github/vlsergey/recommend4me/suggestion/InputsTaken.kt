package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.cast.SaidLines
import io.github.vlsergey.recommend4me.cast.TaskCast

/**
 * HOW A FACET'S TASK TAKES THE INPUTS OF ITS WORKS ([WorkInputs]): the facet's own line on the site left out — of a
 * facet of the site's own, its values written out, no input of it ([ownLine]) —, and of a facet that reads the site's
 * line of characters and pairings, the way chosen of it in the line's place ([TaskCast]), of the works' [lines], their
 * [ids] and the keys of their own context ([context]) read once. The same of the inputs read with the rest of the works
 * ([FacetRead.data]) and of those read anew at every walk over a task made once ([FacetData.withInputs]).
 */
internal class InputsTaken
private constructor(
    private val ownLine: String?,
    private val lines: SaidLines?,
    private val ids: List<Long>,
    private val context: List<List<String>>,
) {
    /** Of the works' inputs [raw], those of the facet's own: its own line left out. */
    fun own(raw: List<InputBlock>): List<InputBlock> = raw.filter { it.name != ownLine }

    /** Of the works' inputs [raw], those of the facet's task: its own, the way of the site's line in its stead. */
    fun of(raw: List<InputBlock>): List<InputBlock> {
        val own = own(raw)
        return lines?.let { TaskCast.of(it, ids, own, context).inputs } ?: own
    }

    companion object {
        /**
         * The inputs of the facet whose own line is [ownLine]: of the works [ids] whose [lines] the facet reads, the
         * way of them read of the keys of their own [context]; of a facet that reads none, nothing of the works kept.
         */
        fun of(ownLine: String?, lines: SaidLines?, ids: List<Long>, context: List<List<String>>) =
            if (lines == null) InputsTaken(ownLine, null, emptyList(), emptyList())
            else InputsTaken(ownLine, lines, ids, context)
    }
}
