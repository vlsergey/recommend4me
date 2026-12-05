package io.github.vlsergey.recommend4me.author

import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.SITE_AUTHOR
import io.github.vlsergey.recommend4me.source.AuthorRole
import org.jooq.DSLContext
import org.jooq.TableField

/**
 * How many works every site gives its authors of every role, as an author's page showed last, kept with the site's
 * author in the dictionaries — told against the works the source keeps of them.
 */
class AuthorWorksSeen(private val db: DSLContext) {

    /** The [counts] [author]'s page showed now; the author bound already, a role not counted left as it was. */
    fun said(author: SiteAuthorRef, counts: Map<AuthorRole, Int>) {
        if (counts.isEmpty()) return
        val a = SITE_AUTHOR
        db.update(a)
            .set(counts.mapKeys { (role, _) -> columnOf(role) })
            .where(a.SOURCE.eq(author.source), a.AUTHOR.eq(author.author))
            .execute()
    }

    /** How many works of every role [author]'s page showed last, by the table's key; a role never counted none. */
    fun of(author: SiteAuthorRef): Map<AuthorRole, Int> {
        val a = SITE_AUTHOR
        val row =
            db.select(AuthorRole.entries.map(::columnOf))
                .from(a)
                .where(a.SOURCE.eq(author.source), a.AUTHOR.eq(author.author))
                .fetchOne() ?: return emptyMap()
        return AuthorRole.entries.mapNotNull { role -> row.get(columnOf(role))?.let { role to it } }.toMap()
    }

    private companion object {
        /** The column of the works of the [role]. */
        fun columnOf(role: AuthorRole): TableField<*, Int?> =
            when (role) {
                AuthorRole.AUTHOR -> SITE_AUTHOR.WORKS_SEEN
                AuthorRole.COAUTHOR -> SITE_AUTHOR.COAUTHORED_SEEN
                AuthorRole.BETA -> SITE_AUTHOR.BETA_SEEN
                AuthorRole.GAMMA -> SITE_AUTHOR.GAMMA_SEEN
            }
    }
}
