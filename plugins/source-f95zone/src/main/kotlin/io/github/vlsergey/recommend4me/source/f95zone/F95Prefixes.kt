package io.github.vlsergey.recommend4me.source.f95zone

import org.jooq.DSLContext

/**
 * The prefixes of the site's thread titles, in the f95zone table of the source database: their names and the group of
 * every one, which decides its facet ([F95Games.facetOfGroup]).
 */
class F95Prefixes(private val db: DSLContext) {

    /** The group of every prefix: prefix id to group name. */
    fun groups(): Map<Int, String?> =
        db.fetch("SELECT ID, GROUP_NAME FROM F95_PREFIX").associate {
            it.get(0, Int::class.java) to it.get(1, String::class.java)
        }

    /** Saves a prefix; a known group stays when [group] is null. */
    fun save(id: Int, name: String, group: String?) {
        val known = db.fetchOne("SELECT GROUP_NAME FROM F95_PREFIX WHERE ID = ?", id)
        if (known == null) db.execute("INSERT INTO F95_PREFIX (ID, NAME, GROUP_NAME) VALUES (?, ?, ?)", id, name, group)
        else
            db.execute(
                "UPDATE F95_PREFIX SET NAME = ?, GROUP_NAME = COALESCE(?, GROUP_NAME) WHERE ID = ?",
                name,
                group,
                id,
            )
    }
}
