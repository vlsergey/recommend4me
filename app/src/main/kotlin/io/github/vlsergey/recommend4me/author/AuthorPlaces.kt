package io.github.vlsergey.recommend4me.author

import io.github.vlsergey.recommend4me.source.FacetRole
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

private val log = LoggerFactory.getLogger(AuthorPlaces::class.java)

/**
 * THE PLACES ON THE WEB AN AUTHOR'S PAGE LISTS AS THEIRS (user, 2026-11-15) — "Места в сети" of fanfics.me: their pages
 * on other sites, in the author's own word. An address every source is asked of ([Source.authorOf]
 * [io.github.vlsergey.recommend4me.source.Source.authorOf]) is an author of another site: the two are one person,
 * merged as the user would merge them, marked as merged by the place of whose page ([MergedBy.Place]) — never two the
 * user told apart or said are partly one, and the user's ✕ taking one out tells them apart. The two are bound at once,
 * a work of either known or not (user, 2026-11-15): the author there is the one the page says.
 */
@Component
class AuthorPlaces(private val stores: Stores, private val binding: AuthorBinding) {

    /** The places the page of [author] of [source] lists now, kept; whatever they make one, merged. */
    fun said(source: String, author: String, urls: List<String>) {
        val authors = stores.source(source)?.authors ?: return
        val owner = SiteAuthorRef(source, author)
        val places = urls.distinct().associateWith { placeOf(owner, it) }
        authors.places.set(owner, places, Instant.now())
        bind(listOf(owner) + places.values.filterNotNull())
        merge(authors, places.map { (url, place) -> AuthorPlace(owner, url, place) })
    }

    /**
     * The word that told the normalized authors [a] and [b] apart, or said they are partly one, taken back: the places
     * their sites' pages list that make them one, merged now as they would have been when said — not waiting till the
     * owner's page is read again. Whether they are one now.
     */
    fun wordTakenBack(a: Long, b: Long): Boolean {
        val authors = stores.types.firstOrNull()?.authors ?: return false
        val sites = authors.sitesOf(listOf(a, b))
        val ofA = sites[a].orEmpty().toSet()
        val ofB = sites[b].orEmpty().toSet()
        val between =
            authors.places.placesOf(ofA + ofB).filter { p ->
                (p.owner in ofA && p.place in ofB) || (p.owner in ofB && p.place in ofA)
            }
        merge(authors, between)
        val oneOfA = ofA.firstOrNull()
        val oneOfB = ofB.firstOrNull()
        return oneOfA != null && oneOfB != null && authors.of(oneOfA) == authors.of(oneOfB)
    }

    /** The authors of the sites [refs] not bound yet bound, each to a normalized author of their own. */
    private fun bind(refs: Collection<SiteAuthorRef>) =
        refs.groupBy({ it.source }, { it.author }).forEach { (source, keys) ->
            stores.source(source)?.let { binding.bind(it, keys) }
        }

    /**
     * The author of another source than [owner]'s the address [url] is the page of; null of none. A page of an author
     * by the name alone — the key a dump gives by it, "name:Lorem" — is the account of the site's own key of that name,
     * of a name one key has (owner, 2026-11-21: the same account, not «name:…» of no work beside it), as the works of
     * the name are ([io.github.vlsergey.recommend4me.item.NamedValues]).
     */
    private fun placeOf(owner: SiteAuthorRef, url: String): SiteAuthorRef? =
        stores.sources
            .filter { it.id != owner.source }
            .firstNotNullOfOrNull { s -> s.source.authorOf(url)?.let { SiteAuthorRef(s.id, ownKeyOf(s, it)) } }

    /** Of the [key] of an author of the source [s] given by the name, the site's own key of a name one key has. */
    private fun ownKeyOf(s: SourceStore, key: String): String {
        val facet = s.schema.facets.firstOrNull { it.role == FacetRole.AUTHOR && it.byName != null }
        val prefix = facet?.byName
        if (facet == null || prefix == null || !key.startsWith(prefix)) return key
        val name = key.removePrefix(prefix)
        val own = s.items.keysNamed(facet.key, listOf(name))[name].orEmpty().filterNot { it.startsWith(prefix) }
        return own.singleOrNull() ?: key
    }

    /**
     * The two authors of the sites of every place of [said] — an author and an account its page lists —: their
     * normalized authors merged, the place's into its owner's, unless one already, or told apart or said to be partly
     * one, as said by the pair of the two. The places said now alone, never every place kept. One at a time: two at
     * once would merge one author twice.
     */
    @Synchronized
    private fun merge(authors: AuthorRepository, said: List<AuthorPlace>) {
        said
            .filter { it.place != null }
            .forEach { p ->
                val owner = authors.of(p.owner)
                val place = authors.of(p.place!!)?.takeIf { it != owner }
                if (
                    owner != null &&
                        place != null &&
                        AuthorRepository.pair(owner, place) !in authors.distinct.toldOf(listOf(owner, place))
                ) {
                    authors.merge(place, owner, Instant.now(), MergedBy.Place(p.owner))
                    log.info("{} merged into {}: a place {} lists", p.place, p.owner, p.url)
                }
            }
    }
}
