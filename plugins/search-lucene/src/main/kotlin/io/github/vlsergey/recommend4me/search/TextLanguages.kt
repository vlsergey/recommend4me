package io.github.vlsergey.recommend4me.search

/**
 * THE LANGUAGE A WORK'S TEXTS ARE STEMMED AS ([Stemmers]): as their field says they are written, else as the work's
 * description is ([io.github.vlsergey.recommend4me.contenttype.StandardLanguages.DESCRIPTION]) — a work's language is
 * told by the application of the whole of its texts as they are written, and answered on as an agent answers (owner,
 * 2026-12-11): the plugin tells no text's language itself.
 */
object TextLanguages {
    /**
     * The language the texts of the [field] of the [doc] are stemmed as: the one its field says it is written in
     * ([SearchField.language]: the site's, the user's or an agent's word) when a stemmer is known of it; else the one
     * its description is written in.
     */
    fun of(field: SearchField, doc: SearchDocument): String =
        field.language?.takeIf { Stemmers.of(it) != Stemmers.DEFAULT || it == Stemmers.DEFAULT }?.let(Stemmers::of)
            ?: Stemmers.of(doc.language)
}
