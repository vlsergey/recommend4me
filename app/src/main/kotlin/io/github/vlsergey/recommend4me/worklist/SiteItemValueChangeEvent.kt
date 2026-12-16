package io.github.vlsergey.recommend4me.worklist

/**
 * The values the works of items of the [source] are given changed — by the user's word on them, by a dictionary they
 * are drafted by, a tag named otherwise ([ListRelisting]) —, the items dated so ([io.github.vlsergey.recommend4me.item
 * .ItemChanges.relist]): their documents of the index of the list and of the search are to be written anew.
 */
data class SiteItemValueChangeEvent(val source: String)
