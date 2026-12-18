package io.github.vlsergey.recommend4me.work

import io.github.vlsergey.recommend4me.item.ItemKey

/*
 * THE ITEMS OF A NORMALIZED WORK CHANGED, told by the application once the dictionaries keep it: what a plugin keeps of
 * a work by its number — in its own database, `PluginDatabase` — moves as a foreign key would have it, listening to
 * them (`@EventListener`).
 */

/** The work [from] merged into [into]: what was of [from] is of [into]. */
data class WorkMergeEvent(val from: Long, val into: Long)

/** The item [item] taken out of [from] to [to]. Its own data moves and both works retain the answers. */
data class WorkItemTakeOutEvent(val item: ItemKey, val to: Long, val from: Long)

/**
 * The item [item] gone from the library: what was of it goes with it; of the work [work] it was of, everything when it
 * was the work's last item ([workGone]).
 */
data class WorkItemRemoveEvent(val item: ItemKey, val work: Long, val workGone: Boolean)
