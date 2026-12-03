package db.ffn

import io.github.vlsergey.recommend4me.source.ffn.FfnMisread
import java.time.OffsetDateTime
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.jooq.DSLContext
import org.jooq.SQLDialect
import org.jooq.impl.DSL
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V3__cyrillic_read_back::class.java)

/**
 * THE TEXTS IN A CYRILLIC ALPHABET THE SITE KEEPS MISREAD, READ BACK (owner, 2026-12-01): what the parser of before its
 * version 6 kept of the works in a language of windows-1251 as the site shows it, "Îáðàòíàÿ ñòîðîíà Ìåäàëè" — the
 * titles of the works, their summaries, the names of their chapters — read back by the rule the parser reads them by
 * now ([FfnMisread]), each work so changed marked changed now: what the application made of its texts is made anew. The
 * texts of the chapters are in the store of the parts, not here: their kept pages, read again by the parser's version
 * 6, give them read back.
 */
@Suppress("ClassName")
class V3__cyrillic_read_back : BaseJavaMigration() {

    override fun migrate(context: Context) {
        val db = DSL.using(context.connection, SQLDialect.H2)
        val now = OffsetDateTime.now()
        // Of the works in a Cyrillic alphabet alone, as the rule of the parser of version 7 reads them
        val works = works(db).filter { FfnMisread.cyrillic(listOfNotNull(it.title, it.annotation)) }
        works.forEach { w ->
            val title = FfnMisread.repaired(w.title)
            val annotation = w.annotation?.let(FfnMisread::repaired)
            if (title != null || annotation != null)
                db.execute(
                    "UPDATE item SET title = ?, site_text_annotation = ?, changed_at = ?, data_at = ? " +
                        "WHERE internal_id = ?",
                    title ?: w.title,
                    annotation ?: w.annotation,
                    now,
                    now,
                    w.id,
                )
        }
        val chapters = works.sumOf { chapters(db, it.id, now) }
        log.info(
            "ffn: of {} works in a Cyrillic alphabet, the texts the site keeps misread read back; {} names of chapters",
            works.size,
            chapters,
        )
    }

    /** A work in a language of windows-1251: its title and its summary as kept. */
    private class Work(val id: Long, val title: String, val annotation: String?)

    private fun works(db: DSLContext): List<Work> =
        db.fetch(
                "SELECT i.internal_id, i.title, i.site_text_annotation FROM item i WHERE EXISTS (SELECT 1 FROM " +
                    "item_facet l WHERE l.item_id = i.internal_id AND l.facet = 'language' AND l.value_key IN (" +
                    FfnMisread.LANGUAGES.joinToString(", ") { "'$it'" } +
                    "))"
            )
            .map { Work(it.get(0, Long::class.java), it.get(1, String::class.java), it.get(2, String::class.java)) }

    /** The names of the chapters of the work [id] read back, the work marked changed [now]; how many. */
    private fun chapters(db: DSLContext, id: Long, now: OffsetDateTime): Int {
        val back =
            db.fetch("SELECT part_id, title FROM part WHERE item_id = ? AND title IS NOT NULL", id).mapNotNull {
                val part = it.get(0, String::class.java)
                FfnMisread.repaired(it.get(1, String::class.java))?.let { title -> part to title }
            }
        back.forEach { (part, title) ->
            db.execute("UPDATE part SET title = ? WHERE item_id = ? AND part_id = ?", title, id, part)
        }
        if (back.isNotEmpty())
            db.execute("UPDATE item SET changed_at = ?, chapters_at = ? WHERE internal_id = ?", now, now, id)
        return back.size
    }
}
