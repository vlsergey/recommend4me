package io.github.vlsergey.recommend4me.preferences

import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.database.WholeKeys
import io.github.vlsergey.recommend4me.database.preferences.tables.references.CATALOGUE_ENTITY_RENAME
import java.time.Instant
import org.jooq.DSLContext
import org.jooq.impl.DSL
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(CatalogueRenameRepository::class.java)

/** An entity of a catalogue the user renamed: the catalogue, the entity's id in it. */
data class CatalogueEntity(val catalogue: String, val entity: String)

/**
 * THE NAMES THE USER GIVES THE ENTITIES OF A CATALOGUE — a universe, a character of Wikidata — over the catalogue's, in
 * the user's preferences: shown everywhere in their place, read in the works' texts as one more name of them. A
 * character is one entity in every universe it is in.
 */
class CatalogueRenameRepository(private val db: DSLContext) {

    /**
     * The names the user gave the entities [which] names, by entity: by their whole keys ([WholeKeys]), every one only
     * with what the queue gave — never every name read to pick from.
     */
    fun namesOf(which: Which<CatalogueEntity>): Map<CatalogueEntity, String> {
        val r = CATALOGUE_ENTITY_RENAME
        val keys = which.keysOr("every name the user gave an entity of a catalogue")
        if (keys != null && keys.isEmpty()) return emptyMap()
        val query = db.select(r.CATALOGUE, r.ENTITY, r.NAME).from(r)
        val rows =
            if (keys == null) query.fetch()
            else query.where(WholeKeys.of(r.CATALOGUE, r.ENTITY, keys.groupBy({ it.catalogue }, { it.entity }))).fetch()
        return rows.associate { CatalogueEntity(it.value1()!!, it.value2()!!) to it.value3()!! }
    }

    /** The name the user gives [entity]; null or blank takes it back. */
    fun rename(entity: CatalogueEntity, name: String?, now: Instant) {
        val r = CATALOGUE_ENTITY_RENAME
        val given = name?.trim()?.takeIf { it.isNotEmpty() }?.take(1000)
        if (given == null) {
            db.deleteFrom(r).where(r.CATALOGUE.eq(entity.catalogue), r.ENTITY.eq(entity.entity)).execute()
            return
        }
        db.insertInto(r)
            .set(r.CATALOGUE, entity.catalogue)
            .set(r.ENTITY, entity.entity)
            .set(r.NAME, given)
            .set(r.RENAMED_AT, now)
            .onDuplicateKeyUpdate()
            .set(r.NAME, given)
            .set(r.RENAMED_AT, now)
            .execute()
    }

    companion object {
        /**
         * The names the user gave in a file of before — the dictionaries' or a type's corrections'
         * `universe_local_name` — copied into the preferences [to], a name given there already kept; nothing of a file
         * that has no such table.
         */
        fun moveFrom(owner: String, from: DSLContext, to: DSLContext) {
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
            val r = CATALOGUE_ENTITY_RENAME
            val rows = from.fetch("SELECT CATALOGUE, ENTRY_ID, NAME, NAMED_AT FROM UNIVERSE_LOCAL_NAME")
            to.transaction { c ->
                val tx = DSL.using(c)
                rows.forEach {
                    tx.insertInto(r)
                        .set(r.CATALOGUE, it.get("CATALOGUE", String::class.java))
                        .set(r.ENTITY, it.get("ENTRY_ID", String::class.java))
                        .set(r.NAME, it.get("NAME", String::class.java))
                        .set(r.RENAMED_AT, it.get("NAMED_AT", java.time.OffsetDateTime::class.java).toInstant())
                        .onDuplicateKeyIgnore()
                        .execute()
                }
            }
            if (rows.isNotEmpty()) log.info("{}: {} names the user gave moved to the preferences", owner, rows.size)
        }
    }
}
