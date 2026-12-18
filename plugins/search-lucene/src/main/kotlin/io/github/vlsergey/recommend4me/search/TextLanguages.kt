package io.github.vlsergey.recommend4me.search

/** Stem with the language of the section being indexed. The site and the chapters can differ. */
object TextLanguages {
    fun of(field: SearchField, doc: SearchDocument): String =
        field.language?.takeIf { Stemmers.of(it) != Stemmers.DEFAULT || it == Stemmers.DEFAULT }?.let(Stemmers::of)
            ?: Stemmers.of(doc.language)
}
