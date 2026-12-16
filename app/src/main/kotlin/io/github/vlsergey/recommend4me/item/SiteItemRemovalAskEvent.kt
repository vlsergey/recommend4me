package io.github.vlsergey.recommend4me.item

/**
 * The removal of works of the [source] from the library was asked — by the user, by a site's reading, by a tag keeping
 * its works out — and journaled ([RemovedItems]): the work of the queue removing them takes them.
 */
data class SiteItemRemovalAskEvent(val source: String)
