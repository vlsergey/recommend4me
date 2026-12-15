package io.github.vlsergey.recommend4me.work

/** The user said two [works] different works. */
data class WorkRelationChangeEvent(val works: List<Long>)
