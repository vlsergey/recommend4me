package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.api.model.ItemPage
import io.github.vlsergey.recommend4me.api.model.ItemQuery
import org.springframework.mock.web.MockHttpServletResponse
import tools.jackson.module.kotlin.jacksonObjectMapper

private val JSON = jacksonObjectMapper()

/** Every version of the page of the list the [query] asks of the [type]: the last of them the page. */
fun ItemsController.versions(type: String, query: ItemQuery): List<ItemPage> {
    val response = MockHttpServletResponse()
    listItems(type, query, response)
    return response.contentAsString.lines().filter { it.isNotBlank() }.map { JSON.readValue(it, ItemPage::class.java) }
}

/** The page of the list the [query] asks of the [type]: the last of its versions. */
fun ItemsController.page(type: String, query: ItemQuery): ItemPage = versions(type, query).last()
