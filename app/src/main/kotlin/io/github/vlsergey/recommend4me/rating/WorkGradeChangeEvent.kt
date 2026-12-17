package io.github.vlsergey.recommend4me.rating

import io.github.vlsergey.recommend4me.item.ItemKey

/**
 * The grade of a work of a content type changed: the user graded or ungraded it — or its item now stands under the
 * grade of another work it was [merged] with, the user's word on a pair, no grade given.
 */
data class WorkGradeChangeEvent(val type: String, val items: List<ItemKey>, val merged: Boolean)
