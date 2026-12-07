package io.github.vlsergey.recommend4me.worklist

import io.github.vlsergey.recommend4me.source.SourceSchema
import io.github.vlsergey.recommend4me.source.TextRole

/**
 * THE TEXTS OF AN ITEM ITS ROWS OF THE INDEX OF THE LIST HOLD WHOLE (owner, 2026-11-22: "everything the search of the
 * duplicates needs taken from the index"; "every text — the fields, not the texts of the chapters — in the index of
 * Lucene"): every text of its own as the user corrected it ([textKeys]) — what a computation over every work reads in
 * one pass of the index, no database read: of the 1.4 million works of ficbook the texts read of the database, a seek
 * of the disk a row, took twelve minutes of a search (2026-11-22). No vector of a text: the search of the duplicates
 * compares the texts by their letters (owner, 2026-12-07).
 */
object ListTexts {

    /** The key of the description among the texts of a source of the [schema]; none of a source of none. */
    fun descriptionOf(schema: SourceSchema): String? = schema.texts.firstOrNull { it.role == TextRole.DESCRIPTION }?.key

    /**
     * The texts a document holds whole, by their keys: every text the site gives a work — its own fields, not the texts
     * of its chapters — and the line of the characters.
     */
    fun textKeys(schema: SourceSchema): List<String> =
        (schema.texts.map { it.key } + listOfNotNull(schema.universeLine)).distinct()

    /** The field of the doc values of the text [key] held whole ([textKeys]): its UTF-8. */
    fun textField(key: String) = "$TEXT$key"

    /** The key of the text of the field [name]; null of a field of no text. */
    fun textKeyOf(name: String): String? = name.takeIf { it.startsWith(TEXT) }?.substring(TEXT.length)

    private const val TEXT = "t:"
}
