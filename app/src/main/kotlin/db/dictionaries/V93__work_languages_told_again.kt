package db.dictionaries

import db.dictionaries.WorkTextLanguages.streamed
import io.github.vlsergey.recommend4me.language.TextLanguage
import io.github.vlsergey.recommend4me.part.PartStore
import io.github.vlsergey.recommend4me.progress.LoggedProgress
import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import java.sql.Timestamp
import java.time.Instant
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V93__work_languages_told_again::class.java)

/**
 * THE LANGUAGES OF THE WORKS TOLD BEFORE OF WHAT IS NO PROSE, OR NAMED BY A CODE OF OLD, TOLD AGAIN (2026-12-11): the
 * search told a work's language of every text of its items, a line of the names of its pairings among them — a hundred
 * Russian names were told Chechen, Tajik, Kyrgyz, of works of no chapter and an annotation of a line —, and named
 * Indonesian `in`, not `id`, as a site names it. Of the [sources], every work the teller answered on
 * ([TextLanguage.TELLER]) none of whose items of the source has a chapter, or whose language is named by a code of old,
 * told again of its own prose alone ([WorkTextLanguages], as [V92__work_languages_told] tells it now): the answer kept
 * of the same language, made the new one of another, taken back of too little prose to tell any; every work changed
 * dated as its answers changed. A work told again in a portion kept is not read again: broken off, it goes on.
 */
@Suppress("ClassName")
class V93__work_languages_told_again(private val sources: List<LanguageSourceFile>) : BaseJavaMigration() {

    override fun canExecuteInTransaction() = false

    override fun migrate(context: Context) {
        val pool = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors())
        try {
            sources.filter { Files.exists(Path.of("${it.file}.mv.db")) }.forEach { again(context.connection, it, pool) }
        } finally {
            pool.shutdown()
        }
    }

    /** Of the source [s], the works whose language the teller told of no prose or named of old, told again. */
    private fun again(c: Connection, s: LanguageSourceFile, pool: ExecutorService) {
        // Every work the teller answered on: its language as answered
        val told = HashMap<Long, String>()
        streamed(
            c,
            "SELECT work, value_key FROM work_facet_correction WHERE facet = ? AND said_by = ?",
            s.field,
            TextLanguage.TELLER,
        ) {
            told[it.getLong(1)] = it.getString(2)
        }
        val workOf = HashMap<Long, Long>()
        streamed(c, "SELECT item, normalized FROM site_work WHERE source = ?", s.id) {
            val work = it.getLong(2)
            if (work in told) workOf[it.getLong(1)] = work
        }
        if (workOf.isEmpty()) return
        WorkTextLanguages.fileOf(s.file).use { file ->
            val chapters = WorkTextLanguages.chaptersOf(file)
            // A work of chapters on any site of the source was told of them: its language stands
            val ofChapters = workOf.filterKeys { it in chapters }.values.toHashSet()
            val progress = LoggedProgress(log, "${s.id}: the languages of the works told again", workOf.size.toLong())
            PartStore(s.folder).use { store ->
                val again = { _: Long, work: Long ->
                    val language = told[work]
                    language != null && (work !in ofChapters || Locale.of(language).language != language)
                }
                WorkTextLanguages.items(file, s.textColumns, chapters, workOf, again) { items ->
                    kept(c, s, WorkTextLanguages.told(items, store, pool), told)
                    progress.advance(items.size.toLong())
                }
            }
            progress.ended()
        }
    }

    /**
     * Of every work told again, each once — taken out of [told] —, its answer kept of the same language, made the new
     * one of another, taken back of none.
     */
    private fun kept(
        c: Connection,
        s: LanguageSourceFile,
        again: List<Pair<ItemTexts, String?>>,
        told: MutableMap<Long, String>,
    ) {
        val now = Timestamp.from(Instant.now())
        val changed = again.mapNotNull { (item, language) ->
            val before = told.remove(item.work) ?: return@mapNotNull null
            if (language == before) null else Triple(item.work, before, language)
        }
        if (changed.isEmpty()) return
        c.prepareStatement("DELETE FROM work_facet_correction WHERE work = ? AND facet = ? AND value_key = ?").use { st
            ->
            changed.forEach { (work, before, _) -> WorkTextLanguages.batched(st, work, s.field, before) }
            st.executeBatch()
        }
        WorkTextLanguages.answered(
            c,
            s.field,
            changed.mapNotNull { (work, _, language) -> language?.let { work to it } },
            now,
        )
        WorkTextLanguages.dated(c, changed.map { it.first }, now)
        log.info(
            "{}: of {} works told again, {} told another language, {} none",
            s.id,
            again.size,
            changed.count { it.third != null },
            changed.count { it.third == null },
        )
    }
}
