package db.ffn

import io.github.vlsergey.recommend4me.source.ffn.FfnMisread
import java.time.OffsetDateTime
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.jooq.DSLContext
import org.jooq.SQLDialect
import org.jooq.impl.DSL
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V4__cyrillic_read_back_by_cyrillic::class.java)

/**
 * THE TEXTS IN A CYRILLIC ALPHABET THE SITE KEEPS MISREAD, READ BACK BY THE RULE OF NOW (owner, 2026-12-03):
 * [V3__cyrillic_read_back] read a text back when it had more misread letters than all other ones, and left a title of
 * misread words among English ones, "Ñûùèê Complete now!", or of one misread letter, "ÅND", as it was. Every work of a
 * language of windows-1251 is read now as the parser reads it ([FfnMisread]): its title, its summary and the names of
 * its chapters together tell whether it is in a Cyrillic alphabet — the summaries V3 read back count as Cyrillic —, and
 * each of them with more misread letters than Cyrillic ones is read back; the work so changed marked changed now.
 */
@Suppress("ClassName")
class V4__cyrillic_read_back_by_cyrillic : BaseJavaMigration() {

    override fun migrate(context: Context) {
        val db = DSL.using(context.connection, SQLDialect.H2)
        val now = OffsetDateTime.now()
        val works = works(db)
        val read = works.count { readBack(db, it, now) }
        log.info("ffn: of {} works of a language of windows-1251, {} read back", works.size, read)
    }

    /** A work of a language of windows-1251: its title and its summary as kept. */
    private class Work(val id: Long, val title: String, val annotation: String?)

    private fun works(db: DSLContext): List<Work> =
        db.fetch(
                "SELECT i.internal_id, i.title, i.site_text_annotation FROM item i WHERE EXISTS (SELECT 1 FROM " +
                    "item_facet l WHERE l.item_id = i.internal_id AND l.facet = 'language' AND l.value_key IN (" +
                    FfnMisread.LANGUAGES.joinToString(", ") { "'$it'" } +
                    "))"
            )
            .map { Work(it.get(0, Long::class.java), it.get(1, String::class.java), it.get(2, String::class.java)) }

    /** The work's texts read back when it is in a Cyrillic alphabet, marked changed [now]; whether any was. */
    private fun readBack(db: DSLContext, work: Work, now: OffsetDateTime): Boolean {
        val chapters =
            db.fetch("SELECT part_id, title FROM part WHERE item_id = ? AND title IS NOT NULL", work.id).map {
                it.get(0, String::class.java) to it.get(1, String::class.java)
            }
        if (!FfnMisread.cyrillic(listOfNotNull(work.title, work.annotation) + chapters.map { it.second })) return false
        val title = FfnMisread.repaired(work.title)
        val annotation = work.annotation?.let(FfnMisread::repaired)
        if (title != null || annotation != null)
            db.execute(
                "UPDATE item SET title = ?, site_text_annotation = ?, changed_at = ?, data_at = ? " +
                    "WHERE internal_id = ?",
                title ?: work.title,
                annotation ?: work.annotation,
                now,
                now,
                work.id,
            )
        val names = chapters.mapNotNull { (part, name) -> FfnMisread.repaired(name)?.let { part to it } }
        names.forEach { (part, name) ->
            db.execute("UPDATE part SET title = ? WHERE item_id = ? AND part_id = ?", name, work.id, part)
        }
        if (names.isNotEmpty())
            db.execute("UPDATE item SET changed_at = ?, chapters_at = ? WHERE internal_id = ?", now, now, work.id)
        return title != null || annotation != null || names.isNotEmpty()
    }
}
