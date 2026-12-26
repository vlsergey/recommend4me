package io.github.vlsergey.recommend4me.source.f95zone

/**
 * The names before '|' form the groups of [F95Pages.pageKeyGroup]. They contain only fixed words and site numbers. A
 * thread, each review of the game, and a dictionary entry are separate even when their numbers coincide.
 */
internal object F95PageKeys {
    fun dictionary(dictionary: SiteDictionary): List<String> = buildSet {
        dictionary.tags.forEach { (id, name) -> if (name.isNotBlank()) add("tag:$id|name") }
        for (prefix in dictionary.prefixes) {
            if (prefix.name.isNotBlank()) add("prefix:${prefix.id}|name")
            if (!prefix.group.isNullOrBlank()) add("prefix:${prefix.id}|group:${F95Games.facetOfGroup(prefix.group)}")
        }
    }
        .toList()

    fun reviews(site: String, page: ReviewPage): List<String> = buildSet {
        for (review in page.reviews) {
            val key = "review:$site:${review.reviewId}"
            add("$key|text")
            if (review.author != null) add("$key|author")
            if (review.stars != null) add("$key|stars")
            if (review.postedAt != null) add("$key|posted")
        }
    }
        .toList()

    /** A compact copy or a guest's page cannot stand for the extra information on a member's full page. */
    fun thread(site: String, page: ThreadPage, fresh: Boolean, loggedIn: Boolean): List<String> {
        if (!page.hasFirstPost) return emptyList()
        val key = "thread:$site"
        return buildSet {
            add("$key|post")
            if (fresh) add("$key|fresh")
            if (loggedIn) add("$key|member")
            if (!page.spoilersHidden) add("$key|visible")
            if (!page.headerOutdated) add("$key|header")
            header(key, page)
            post(key, page)
        }
            .toList()
    }

    private fun MutableSet<String>.header(key: String, page: ThreadPage) {
        if (page.title != null) add("$key|title")
        if (page.title?.version != null) add("$key|version")
        if (page.ratingAverage != null) add("$key|rating")
        if (page.ratingCount != null) add("$key|votes")
        if (page.reviewCount != null) add("$key|reviews")
        for ((id, name) in page.prefixes) {
            add("$key|prefix:$id")
            if (name.isNotBlank()) add("$key|prefixName:$id")
        }
        page.tags.forEach { add("$key|tag:$it") }
    }

    private fun MutableSet<String>.post(key: String, page: ThreadPage) {
        if (page.overview != null) add("$key|overview")
        if (page.overviewSpoilers != null) add("$key|spoilers")
        if (page.genre != null) add("$key|genre")
        if (page.changelog != null) add("$key|changelog")
        if (page.changelogLatest != null) add("$key|latest")
        if (page.developerNotes != null) add("$key|notes")
        page.attributes.keys.forEach { add("$key|attribute:$it") }
        page.attributeFacets.forEach { (facet, values) ->
            values.forEach { add("$key|$facet:${it.key}") }
        }
    }
}
