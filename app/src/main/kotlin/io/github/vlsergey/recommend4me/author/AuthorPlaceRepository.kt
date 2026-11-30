package io.github.vlsergey.recommend4me.author

import io.github.vlsergey.recommend4me.database.AskedPairs
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.SITE_AUTHOR_PLACE
import java.time.Instant
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * The places on the web the authors' pages on the sites list as theirs ("Места в сети" of fanfics.me), as each page
 * showed them last, in the dictionaries: every address, and of one that is an author's page of another source, that
 * author.
 */
class AuthorPlaceRepository(private val db: DSLContext) {

    /** The places [owner]'s page lists now — every address with the author of another source it is, if any. */
    fun set(owner: SiteAuthorRef, places: Map<String, SiteAuthorRef?>, now: Instant) = db.transaction { c ->
        val p = SITE_AUTHOR_PLACE
        val tx = DSL.using(c)
        tx.deleteFrom(p).where(p.SOURCE.eq(owner.source), p.AUTHOR.eq(owner.author)).execute()
        places.forEach { (url, place) ->
            tx.insertInto(p)
                .set(p.SOURCE, owner.source)
                .set(p.AUTHOR, owner.author)
                .set(p.URL, url)
                .set(p.PLACE_SOURCE, place?.source)
                .set(p.PLACE_AUTHOR, place?.author)
                .set(p.SAID_AT, now)
                .execute()
        }
    }

    /**
     * The places the pages of [owners] list that are authors of other sources, as they were said last: by the first
     * columns of the key, the owners joined to them ([AskedPairs]).
     */
    fun placesOf(owners: Collection<SiteAuthorRef>): List<AuthorPlace> {
        if (owners.isEmpty()) return emptyList()
        val p = SITE_AUTHOR_PLACE
        val asked = AskedPairs.of(owners.map { it.source to it.author })
        return db.select(p.SOURCE, p.AUTHOR, p.URL, p.PLACE_SOURCE, p.PLACE_AUTHOR)
            .from(asked.table.join(p).on(p.SOURCE.eq(asked.first), p.AUTHOR.eq(asked.second)))
            .where(p.PLACE_SOURCE.isNotNull, p.PLACE_AUTHOR.isNotNull)
            .fetch { r ->
                AuthorPlace(
                    SiteAuthorRef(r.value1()!!, r.value2()!!),
                    r.value3()!!,
                    SiteAuthorRef(r.value4()!!, r.value5()!!),
                )
            }
    }
}

/** A place an author's page lists: whose page, its address, and the author of another source it is, if any. */
data class AuthorPlace(val owner: SiteAuthorRef, val url: String, val place: SiteAuthorRef?)
