package io.github.vlsergey.recommend4me.tag

import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(TagCatalogue::class.java)

/**
 * What every one of the catalogues of tags finds by [text] in the [languages] — an id or a page's address is the entry
 * itself —, each entry with its catalogue's id; a catalogue that does not answer finds none. A BOUNDARY: a catalogue is
 * a plugin asking its service, which may fail in any way — logged, the other catalogues and what the application keeps
 * of its own are found still.
 */
@Suppress("TooGenericExceptionCaught")
fun List<TagCatalogue>.found(text: String, languages: List<String>): List<Pair<String, TagEntry>> = flatMap { c ->
    try {
        c.find(text, languages).map { c.id to it }
    } catch (e: Exception) {
        log.warn("The catalogue {} did not answer the search of '{}': {}", c.id, text, e.message)
        emptyList()
    }
}
