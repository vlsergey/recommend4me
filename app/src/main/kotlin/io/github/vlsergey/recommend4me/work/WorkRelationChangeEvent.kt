package io.github.vlsergey.recommend4me.work

/** The user said two [works] of the content type [type] different works. */
data class WorkRelationChangeEvent(val type: String, val works: List<Long>)
