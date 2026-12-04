package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.source.Stores
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service

private val log = LoggerFactory.getLogger(FandomLettingGo::class.java)

/**
 * THE USER LETS GO OF A SITE'S FANDOM NO WORK HAS (owner, 2026-12-04, of universe 12667): what the letting go of the
 * unused fandoms ([UnusedFandoms]) keeps — a fandom of a name of its own beside those works have, "Working!!!" of
 * ficbook's dump beside the site's "anime_and_manga/working" — is the user's to see on the screen of its universe and
 * let go of. The universe stays, of the other sites' fandoms bound to it: a fandom works have, or the last of its
 * universe, is kept. A site's page naming the fandom again binds it anew, as any fandom first seen.
 */
@Service
class FandomLettingGo(
    private val stores: Stores,
    private val normalization: FandomNormalization,
    private val events: ApplicationEventPublisher,
) {
    /** [site] let go of; the universe it was bound to, null of a site's fandom not bound. */
    fun letGo(site: SiteFandomRef): Long? {
        val works = worksOf(site)
        if (works > 0)
            throw Refusal.FANDOM_HAS_WORKS.refuse(
                HttpStatus.CONFLICT,
                "${works} works of ${site.source} have the fandom ${site.key}",
                "works" to works,
            )
        val universe =
            stores.withUniverses().first().universes.fandoms.transaction { f ->
                val universe = f.sites.fandomOf(site) ?: return@transaction null
                if (f.sites.sitesOf(universe).size < 2)
                    throw Refusal.FANDOM_LAST.refuse(
                        HttpStatus.CONFLICT,
                        "The fandom ${site.key} of ${site.source} is the last of universe $universe",
                    )
                f.sites.unbind(site)
                universe
            } ?: return null
        log.info("{} of {}, of no work, let go of by the user: universe {} stays", site.key, site.source, universe)
        // Named anew of the fandoms it keeps, in the queue; the works drafted by the dictionary read again
        normalization.renameLater(listOf(universe))
        events.publishEvent(UniverseChangeEvent)
        return universe
    }

    /** The works of its site [site] is of, counted now: the count kept may be older than the site's last pages. */
    private fun worksOf(site: SiteFandomRef): Int {
        val s = stores.withUniverses().flatMap { it.sources }.firstOrNull { it.id == site.source }
        val facet = s?.let { UniverseFacet.fandomFacet(it.schema) }
        return facet?.let { s.items.valueUsesOf(it, listOf(site.key))[site.key] } ?: 0
    }
}
