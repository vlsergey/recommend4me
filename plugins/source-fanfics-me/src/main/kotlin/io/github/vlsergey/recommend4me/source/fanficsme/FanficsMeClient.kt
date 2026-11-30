package io.github.vlsergey.recommend4me.source.fanficsme

import io.github.vlsergey.recommend4me.source.PacedSite
import io.github.vlsergey.recommend4me.source.SourceSettings
import java.time.Duration
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(FanficsMeClient::class.java)

/**
 * The requests of fanfics.me: one at a time, the pause of the source's settings apart ([PacedSite]), saying what asks.
 * A request the site fails — an error of its own, no answer — is asked again after a wait, [ATTEMPTS] times in all.
 */
class FanficsMeClient(private val site: PacedSite, private val settings: SourceSettings) {

    /** The page at [url]; null when the site has none (404). */
    fun get(url: String): String? {
        var failure = ""
        repeat(ATTEMPTS) { attempt ->
            if (attempt > 0) Thread.sleep(RETRY_WAIT.toMillis() * attempt)
            val answer = site.page(url, settings)
            when (answer.status) {
                HTTP_OK -> return answer.body
                HTTP_NOT_FOUND -> return null
                null -> failure = "no answer of $url: ${answer.failure}"
                else -> failure = "the site answered ${answer.status} to $url"
            }
            log.warn("{} (attempt {} of {})", failure, attempt + 1, ATTEMPTS)
        }
        error(failure)
    }

    companion object {
        /** Says what asks: a personal recommender reading the site's lists. */
        const val USER_AGENT = "recommend4me-bot (a personal recommender)"

        /** The pause between two requests unless the user sets another. */
        val PAUSE: Duration = Duration.ofSeconds(1)

        private val RETRY_WAIT: Duration = Duration.ofSeconds(15)
        private const val ATTEMPTS = 3
        private const val HTTP_OK = 200
        private const val HTTP_NOT_FOUND = 404
    }
}
