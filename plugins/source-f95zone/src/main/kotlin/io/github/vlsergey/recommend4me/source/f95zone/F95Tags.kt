package io.github.vlsergey.recommend4me.source.f95zone

import org.jooq.DSLContext

/**
 * The tags' names as the source database keeps them: the names of the facet values of tags, and which of them were
 * inferred from the thread pages ([TagNames.infer]) rather than given by the site's dictionary.
 */
class F95Tags(private val db: DSLContext) {

    /** The names the tags [ids] have in the application's names of facet values. */
    fun names(ids: Set<Int>): Map<Int, String> =
        db.fetch("SELECT VALUE_KEY, NAME FROM FACET_VALUE WHERE FACET = ?", F95Zone.TAG)
            .mapNotNull { r ->
                r.get(0, String::class.java)
                    .toIntOrNull()
                    ?.takeIf { it in ids }
                    ?.let { it to r.get(1, String::class.java) }
            }
            .toMap()

    fun inferred(): Set<Int> = db.fetch("SELECT ID FROM F95_INFERRED_TAG").map { it.get(0, Int::class.java) }.toSet()

    fun replaceInferred(ids: Collection<Int>) {
        db.transaction { c ->
            val tx = org.jooq.impl.DSL.using(c)
            tx.execute("DELETE FROM F95_INFERRED_TAG")
            ids.forEach { tx.execute("INSERT INTO F95_INFERRED_TAG (ID) VALUES (?)", it) }
        }
    }

    fun forgetInferred(ids: Collection<Int>) {
        ids.forEach { db.execute("DELETE FROM F95_INFERRED_TAG WHERE ID = ?", it) }
    }
}
