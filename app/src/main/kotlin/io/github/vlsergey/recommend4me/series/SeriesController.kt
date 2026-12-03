package io.github.vlsergey.recommend4me.series

import io.github.vlsergey.recommend4me.api.SeriesApi
import io.github.vlsergey.recommend4me.api.model.SeriesDetails
import io.github.vlsergey.recommend4me.api.model.SeriesPage
import io.github.vlsergey.recommend4me.item.ItemKey
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

@RestController
class SeriesController(private val views: SeriesViews) : SeriesApi {

    override fun listSeries(
        type: String,
        search: String?,
        with: List<String>?,
        without: List<String>?,
        said: Boolean?,
        toVisit: Boolean?,
        minSites: Int,
        minAloneSites: Int,
        offset: Int,
        limit: Int,
    ): ResponseEntity<SeriesPage> =
        views
            .page(
                type,
                SeriesFilter(search, with.orEmpty(), without.orEmpty(), said, toVisit, minSites, minAloneSites),
                offset,
                limit,
            )
            ?.let { ResponseEntity.ok(it) } ?: ResponseEntity.notFound().build()

    override fun getSeries(type: String, id: Long): ResponseEntity<SeriesDetails> =
        views.one(type, id)?.let { ResponseEntity.ok(it) } ?: ResponseEntity.notFound().build()

    override fun takeOutOfSeries(type: String, source: String, item: Long): ResponseEntity<Unit> =
        if (views.takeOut(type, ItemKey(source, item))) ResponseEntity.noContent().build()
        else ResponseEntity.notFound().build()
}
