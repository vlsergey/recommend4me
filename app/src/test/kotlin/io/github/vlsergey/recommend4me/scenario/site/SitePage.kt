package io.github.vlsergey.recommend4me.scenario.site

import io.github.vlsergey.recommend4me.source.FacetValue

/**
 * The page of a work of a site of the tests: a line "<field>: <value>" of every field it states, the work named by the
 * page's address. A site reads the fields it knows and refuses any other, so a scenario's table naming a field its site
 * has not fails at once.
 */
class SitePage(private val fields: Map<String, String>) {
    /** The value of the [field], blank when the page does not state it. */
    operator fun get(field: String): String = fields[field].orEmpty()

    /** The values of the [field] split by commas, none of a blank one. */
    fun list(field: String): List<String> = get(field).split(',').map { it.trim() }.filter { it.isNotEmpty() }

    /**
     * The values "<key>:<name>" of the [field] split by commas, the key before the last colon: a key may hold one
     * ("name:Nova").
     */
    fun named(field: String): List<FacetValue> =
        list(field).map { FacetValue(it.substringBeforeLast(':'), it.substringAfterLast(':')) }

    /** The page as the site gives it. */
    fun html(): String = fields.entries.joinToString("\n") { "${it.key}: ${it.value}" }

    /** The fields the site reads, the page's every other field refused. */
    fun only(vararg known: String): SitePage {
        val unknown = fields.keys - known.toSet()
        require(unknown.isEmpty()) { "the site reads no field $unknown of its pages" }
        return this
    }

    companion object {
        /** The page as the site gives it, read. */
        fun read(html: String) =
            SitePage(
                html
                    .lines()
                    .filter { it.isNotBlank() }
                    .associate { it.substringBefore(':').trim() to it.substringAfter(':', "").trim() }
            )

        /** The work's key of a page of a work, the last piece of its address. */
        fun workOf(url: String) = url.substringAfterLast('/')
    }
}
