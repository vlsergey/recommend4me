package db.dictionaries

import java.time.OffsetDateTime
import org.jooq.DSLContext
import org.jooq.impl.DSL
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(RenamesBeforeV6::class.java)

/**
 * THE NAMES THE USER GAVE THE UNIVERSES AND THEIR CHARACTERS COPIED TO THE PREFERENCES BEFORE V6 DROPS THEM
 * (`V6__renames_moved.sql`): done with a file of the dictionaries as it is, before its migrations — of an older file
 * alone, one a test or a new start makes of the schema has no such table. Of the migrations: their package, its own
 * plain statements, nothing of the application's.
 */
object RenamesBeforeV6 {
    /**
     * The names of the dictionaries [from]'s `universe_local_name` copied into the preferences [to]'s
     * `catalogue_entity_rename`, a name given there already kept; nothing of a file that has no such table.
     */
    fun copy(from: DSLContext, to: DSLContext) {
        val present =
            from.fetchExists(
                DSL.selectOne()
                    .from("INFORMATION_SCHEMA.TABLES")
                    .where(
                        DSL.field("TABLE_SCHEMA").eq("PUBLIC"),
                        DSL.field("TABLE_NAME").eq("UNIVERSE_LOCAL_NAME"),
                    )
            )
        if (!present) return
        val rows = from.fetch("SELECT CATALOGUE, ENTRY_ID, NAME, NAMED_AT FROM UNIVERSE_LOCAL_NAME")
        to.transaction { c ->
            val tx = DSL.using(c)
            rows.forEach {
                val catalogue = it.get("CATALOGUE", String::class.java)
                val entity = it.get("ENTRY_ID", String::class.java)
                tx.execute(
                    "INSERT INTO catalogue_entity_rename (catalogue, entity, name, renamed_at) SELECT ?, ?, ?, ? " +
                        "WHERE NOT EXISTS (SELECT 1 FROM catalogue_entity_rename WHERE catalogue = ? AND entity = ?)",
                    catalogue,
                    entity,
                    it.get("NAME", String::class.java),
                    it.get("NAMED_AT", OffsetDateTime::class.java),
                    catalogue,
                    entity,
                )
            }
        }
        if (rows.isNotEmpty()) log.info("dictionaries: {} names the user gave moved to the preferences", rows.size)
    }
}
