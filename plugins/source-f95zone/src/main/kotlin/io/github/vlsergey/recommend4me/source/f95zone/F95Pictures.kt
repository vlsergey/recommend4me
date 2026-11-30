package io.github.vlsergey.recommend4me.source.f95zone

import io.github.vlsergey.recommend4me.source.SitePictures
import io.github.vlsergey.recommend4me.source.SourceContext

/** How the pictures of the games are downloaded: the original before the preview the feed lists, as the client asks. */
class F95Pictures(private val client: SourceClient) : SitePictures {

    override fun pictureAddresses(url: String): List<String> = listOf(F95Client.originalOf(url), url).distinct()

    override fun pictureHeaders(url: String, context: SourceContext): Map<String, String> =
        mapOf("User-Agent" to client.of(context).userAgent)
}
