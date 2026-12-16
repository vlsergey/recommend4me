package io.github.vlsergey.recommend4me.item

/**
 * WHAT A SITE SAYS OF THESE ITEMS OF A SOURCE WAS WRITTEN — a page the browser sent, a kept page read again by a new
 * parser, a page a source's job downloaded: told by the source's store alone. Whatever is made of the site's data
 * listens to it — the binding of the items, their authors, tags and fandoms to the normalized ones, their texts
 * encoded, the index of the list, the models of the fields, the names of the tags (user, 2026-11-19: "both of those
 * must listen to: the extension brought a new page"; owner, 2026-12-16: different events of different entities, not one
 * event of a work told of them all).
 */
data class SiteItemWriteEvent(val source: String, val ids: List<Long>)
