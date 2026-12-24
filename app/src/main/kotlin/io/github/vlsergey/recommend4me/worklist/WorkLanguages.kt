package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.contenttype.StandardLanguages
import io.github.vlsergey.recommend4me.item.filterId
import io.github.vlsergey.recommend4me.source.SourceStore
import java.time.Instant

/** The list has committed a change to the chapter texts of one or more works. */
data class WorkChapterTextChangeEvent(val type: String)

/** The effective language changed in the list, including a language becoming known or being cleared. */
data class WorkLanguageChangeEvent(val type: String)

/** Both writers and the reader of word statistics use the same language of the work. */
internal fun SourceStore.languageFilter(): String? = schema.facet(StandardLanguages.KEY)?.let { filterId(this, it) }

internal fun ListRow.languageChanged(kept: KeptRow?, filter: String?): Boolean =
    filter != null && facets[filter]?.firstOrNull() != kept?.facets?.get(filter)?.firstOrNull()

/** A change to another field must leave the previous language date intact. */
internal fun ListRow.datingLanguage(kept: KeptRow?, filter: String?, at: Instant, changed: () -> Unit): ListRow {
    if (!languageChanged(kept, filter)) return this
    changed()
    return dated(WorkDatum.WORK_LANGUAGE, at)
}
