package io.github.vlsergey.recommend4me.worklist

/**
 * The documents of items of the [source] in the index of the list outdated — of works the user's word changed, or
 * holding a value a dictionary changed ([ListRelisting]) —, the items asked to be written anew: the writing of the
 * source's index takes them.
 */
data class SiteItemListingOutdateEvent(val source: String)
