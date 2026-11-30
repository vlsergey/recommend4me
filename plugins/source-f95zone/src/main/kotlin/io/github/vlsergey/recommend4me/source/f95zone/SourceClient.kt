package io.github.vlsergey.recommend4me.source.f95zone

import io.github.vlsergey.recommend4me.source.SourceContext
import tools.jackson.databind.json.JsonMapper

/**
 * The one client of the source: every request, of a job, of the reviews or of a picture's headers, waits for the one
 * before. Made on the first request, of the source's settings; [json] reads its answers and the pages the browser
 * sends.
 */
class SourceClient(val json: JsonMapper) {

    private var client: F95Client? = null

    @Synchronized
    fun of(context: SourceContext): F95Client = client ?: F95Client(context.settings, json).also { client = it }
}
