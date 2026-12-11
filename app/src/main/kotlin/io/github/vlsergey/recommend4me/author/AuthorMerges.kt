package io.github.vlsergey.recommend4me.author

import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.SITE_AUTHOR
import io.github.vlsergey.recommend4me.database.oneOf
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * THE MERGES OF THE NORMALIZED AUTHORS as the dictionary keeps them, every author of a site with the normalized author
 * it is bound to, how and when: the authors of several authors of the sites ([merged]), and what each merge of the
 * user's brought ([mergedByUser]) — read whole, of a search's.
 */
class AuthorMerges(
    private val db: DSLContext,
    /** The authors of the sites of the normalized authors, by their ids. */
    private val sitesOf: (Collection<Long>) -> Map<Long, List<SiteAuthorRef>>,
) {
    /**
     * Of every normalized author the user merged another into, the authors of the sites each merge of the user's
     * brought — those bound at the moment of an author of the sites the user merged —, apart from the rest of the
     * author's: what the user said is one person, read whole by what [reads] ([MergedSides]).
     */
    fun mergedByUser(reads: WholeReads): Map<Long, List<Set<SiteAuthorRef>>> {
        val a = SITE_AUTHOR
        val ids =
            reads
                .check("every normalized author the user merged into")
                .let { _ -> db }
                .selectDistinct(a.NORMALIZED)
                .from(a)
                .where(a.MERGED_BY.eq(AuthorRepository.USER))
                .fetch { it.value1()!! }
        return ids.chunked(BATCH)
            .flatMap { chunk ->
                db.select(a.NORMALIZED, a.SOURCE, a.AUTHOR, a.MERGED_BY, a.BOUND_AT)
                    .from(a)
                    .where(a.NORMALIZED.oneOf(chunk))
                    .fetch()
            }
            .groupBy { it.value1()!! }
            .mapValues { (_, rows) ->
                val all = rows.map { SiteAuthorRef(it.value2()!!, it.value3()!!) }.toSet()
                rows
                    .filter { it.value4() == AuthorRepository.USER }
                    .map { it.value5()!! }
                    .distinct()
                    .map { at ->
                        rows.filter { it.value5() == at }.map { SiteAuthorRef(it.value2()!!, it.value3()!!) }.toSet()
                    }
                    .filter { it.size < all.size }
            }
            .filterValues { it.isNotEmpty() }
    }

    /** Every normalized author of several authors of the sites, with them: read whole by what [reads]. */
    fun merged(reads: WholeReads): Map<Long, List<SiteAuthorRef>> {
        val ids =
            reads
                .check("every normalized author of several")
                .let { _ -> db }
                .select(SITE_AUTHOR.NORMALIZED)
                .from(SITE_AUTHOR)
                .groupBy(SITE_AUTHOR.NORMALIZED)
                .having(DSL.count().gt(1))
                .fetch { it.value1()!! }
        return sitesOf(ids)
    }

    private companion object {
        /** The authors asked for by one query at most: a list of keys in a query, not a meaning. */
        const val BATCH = 1000
    }
}
