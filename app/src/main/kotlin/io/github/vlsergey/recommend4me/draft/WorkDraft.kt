package io.github.vlsergey.recommend4me.draft

import io.github.vlsergey.recommend4me.value.ValueKey

/**
 * A VALUE A WORK IS DRAFTED, before the user says anything: of the [facet], the value [key] — of a facet of tags, a tag
 * by its number — read from the site's value [from], as written. Of a source's drafts of the layer
 * ([io.github.vlsergey.recommend4me.universe.LayerDraft]) and the tags drafted of the site's tags ([TagDrafts]) alike;
 * made as the works are read ([WorkDrafts]), never kept.
 */
data class WorkDraft(val facet: String, val key: ValueKey, val from: String)
