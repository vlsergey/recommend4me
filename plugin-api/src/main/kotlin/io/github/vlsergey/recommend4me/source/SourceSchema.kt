package io.github.vlsergey.recommend4me.source

import io.github.vlsergey.recommend4me.contenttype.StandardFacet
import io.github.vlsergey.recommend4me.contenttype.StandardNumber
import io.github.vlsergey.recommend4me.contenttype.StandardSignal

/**
 * What a source knows of its items beyond the title, and how the application uses each thing. Everything is by its key:
 * what the user is shown it by are words of the interface — of the source's own namespace, or the standard one
 * ([I18nKeys][io.github.vlsergey.recommend4me.i18n.I18nKeys]).
 */
class SourceSchema(
    val facets: List<FacetDef> = emptyList(),
    val numbers: List<NumberDef> = emptyList(),
    val texts: List<TextDef> = emptyList(),
    /**
     * The source keeps the opinions of other people as reviews; its name of them ("Reviews", "Comments") is its word
     * "reviews".
     */
    val reviews: Boolean = false,
    /** The source keeps the text of a work in parts; its name of them ("Chapters") is its word "parts". */
    val parts: Boolean = false,
    /**
     * Whether an item has a version that changes (a game's release) or is the same work whatever is added to it (a
     * book).
     */
    val versioned: Boolean = false,
    /**
     * The key of the text ([texts]) where the site writes the characters and pairings of a work as its author pleases
     * (ficbook's "Пэйринг и персонажи"): shown above the characters and pairings the application works out of it
     * ([UniverseFacets][io.github.vlsergey.recommend4me.universe.UniverseFacets]).
     */
    val universeLine: String? = null,
    /**
     * The key of the facet ([facets]) the site tells by whether a work is fan fiction or an original one (ficbook's
     * fandoms, "Ориджиналы" among them; author.today's genres, "Фанфик" among them): shown above the kind of the work's
     * universe the application keeps.
     */
    val kindFrom: String? = null,
    /**
     * The pictures of a work tell what it is — a game's screenshots — and are shown before its texts; otherwise its
     * cover is a picture beside them (a book's).
     */
    val picturesTell: Boolean = false,
) {
    fun facet(key: String): FacetDef? = facets.firstOrNull { it.key == key }

    fun number(key: String): NumberDef? = numbers.firstOrNull { it.key == key }

    fun text(key: String): TextDef? = texts.firstOrNull { it.key == key }
}

/**
 * A categorical property of items: tags, an engine, a status, a developer, a fandom. An item has any number of values
 * of a facet; a value has a stable key and a name to show (they may be the same).
 */
class FacetDef(
    val key: String,
    /** The list can be filtered by it: a drop-down of its values. */
    val filter: Boolean = false,
    /** The model reads it: every value seen in at least two rated works is a feature. */
    val feature: Boolean = true,
    /**
     * Facets of different sources of one content type with the same [shared] key are one facet for the model and the
     * filters ("author", "tag"); null — the facet is the source's alone.
     */
    val shared: String? = null,
    /** How much a match of a search in its values says of the item, 0 — not searched. */
    val searchWeight: Float = 0f,
    /** Shown on the card of an item. */
    val onCard: Boolean = false,
    /**
     * The facet names who made the work — the author, the developer: a search for the whole name finds the work first.
     */
    val names: Boolean = false,
    /**
     * The items without a value of it are a line of the filter (a game with no status is "in development"), named by
     * the source's word "facet.<key>.none".
     */
    val none: Boolean = false,
    /**
     * The values a work should have are worked out from its text and its other values, and shown to the user to confirm
     * or reject — for tags a site leaves to its authors, who set them carelessly or not at all.
     */
    val suggest: Boolean = false,
    /**
     * The values of the facet are worked out from the work's texts and its other values and given to it as its own —
     * the site's values are only examples to learn from (pairings and characters a site leaves to its authors to write
     * as they please). The values the site gives that do not fit are shown marked; the user corrects the worked out
     * ones as any other.
     */
    val infer: Boolean = false,
    /**
     * The key of a text ([TextDef]) holding the facet's values as the site writes them: shown above the worked out
     * values, and read by the suggester.
     */
    val original: String? = null,
    /** What the facet tells of the work, for the card to put it where it decides; null — one among the rest. */
    val role: FacetRole? = null,
    /** The standard facet of the content type this one is ([StandardFacet.asFacet]); null — the source's own. */
    val standard: StandardFacet? = null,
    /**
     * The facet is of the application's layer over the sources — the standard values worked out for every work, the
     * universe, the characters — and its values are corrected: the user's answers are a patch of the source, whoever
     * reads it. A facet of the site is the site's word as it is: shown, read by the model, never corrected.
     */
    val editable: Boolean = false,
    /**
     * The key of a facet of the site whose values are this one's examples, matched by their names — the site's tags of
     * the standard tags: the model learns from them, a value the site has raises the chance of the work's, one it lacks
     * says little ([SuggestionTask.lackWeight][io.github.vlsergey.recommend4me.suggestion.SuggestionTask.lackWeight]).
     */
    val examplesFrom: String? = null,
    /**
     * Of a facet of the layer: the key of the facet of the site that is the site's own word on it — its tags of the
     * work's tags, its fandoms of the universes, its line of pairings and characters of the characters — shown right
     * above it, to answer by; null when the site has none.
     */
    val originalFacet: String? = null,
    /**
     * A work has one value of it at most — the language of a book: of the values the model works out the likeliest
     * alone is given, and a value the user adds takes the place of every other. Of a facet of the site's own, the site
     * gives one at most, and the source's file keeps it in a column of the item's row, not in a row of its own: the
     * source's migrations make the column, of the type the site's values have — an `ENUM` of a closed list of them
     * (owner, 2026-12-06: "direction, age rating, status are all singular: columns of the table of the works, not a
     * table of key/key/value; maybe even an enum").
     */
    val single: Boolean = false,
    /**
     * The user may say the work's values of it are all named — the languages of a game: the others are then not offered
     * and count as rejected for the model; the button "No other values".
     */
    val completable: Boolean = false,
    /**
     * Of a facet of one value the model works out ([single], [infer]): every work has one — the age rating — the
     * likeliest given however likely, not only one more likely than not.
     */
    val required: Boolean = false,
    /**
     * Of a facet the model works out ([infer]): the most values the model gives one work, the likeliest — a hard limit
     * whatever its cutoff lets through (user, 2026-11-17); null: none.
     */
    val most: Int? = null,
    /**
     * The prefix of the keys of values the site gave by their names alone — a dump of it, the site's own keys unknown:
     * such a key and the site's own key of a value of the name after it are one value ("name:Lorem" and the key of the
     * author Lorem: one person, the name an account of the site) — of the authors, as soon as a page gives the key of a
     * name, every item of the name is given the key in its place; null: no such keys.
     */
    val byName: String? = null,
    /**
     * Its values are people of the site keyed as its authors are ([FacetRole.AUTHOR]) who are not the work's authors —
     * its betas, its gammas: each bound to a normalized author as an author is, one with the author of that key, never
     * an author of the work.
     */
    val people: Boolean = false,
    /**
     * The key of another facet of the source whose part this one is (owner, 2026-12-01: "a field of the co-authors of
     * its own for the plugin, the author and the co-authors one array for the core"): the plugin writes it apart, from
     * what shows it — a list's card shows a work's author alone, the work's own page its co-authors too, and neither
     * wipes the other's —, and the application sees no facet of it, only the facet [partOf] with this one's values
     * after its own, in their order.
     */
    val partOf: String? = null,
    /**
     * The site does not keep the facet's values: they are told of what it keeps ([Told]) — the age ratings a work of
     * author.today may have, of its flag "18+" —, read so and never written.
     */
    val told: Told? = null,
    /**
     * The site gives the work the facet's value when its [originalFacet] lets one alone — the age rating of a site
     * stating one: read so and never written.
     */
    val givenByOriginal: Boolean = false,
)

/**
 * THE VALUES OF A FACET THE SITE DOES NOT KEEP, TOLD OF WHAT IT KEEPS (owner, 2026-12-06: "the values are kept in the
 * database in the form closest to the site"): of the value of the site's own facet [by], each of its values the values
 * it [means] — a value of none, or a work of none, telling nothing —; of no facet, every work of the site [always]
 * alike — a game of F95zone, for adults whatever it is. The site's word kept as it is, its meaning on the application's
 * scale the plugin's.
 */
class Told
private constructor(
    private val by: String?,
    private val means: Map<String, List<String>>,
    private val always: List<String>,
) {
    /** What the work whose own values are [own] has of the facet told. */
    fun of(own: Map<String, List<String>>): List<String> =
        if (by == null) always else own[by].orEmpty().flatMap { means[it].orEmpty() }.distinct()

    companion object {
        /** Of the value of the site's facet [by]: each of its values the keys of the values it [means]. */
        fun by(by: String, means: Map<String, List<String>>) = Told(by, means, emptyList())

        /** Every work of the site alike: the keys of the values it has. */
        fun always(values: List<String>) = Told(null, emptyMap(), values)
    }
}

/**
 * What a facet tells of a work. The card of a work is the same for every source: the facts that decide whether to read
 * or play it first, the rest on demand — and a role says which are which.
 */
enum class FacetRole {
    /** Who made the work: the author, the developer — their other works are shown with the user's grades. */
    AUTHOR,

    /** The series the work is a part of — its other parts are shown with the user's grades. */
    SERIES,

    /** Whether the work is finished, still written, abandoned. */
    STATUS,

    /** What the work is made as or in: a novel, a story; an engine. */
    FORM,

    /** What is in the work: the genres, the tags, the fandom — the facts the user decides by. */
    CONTENT,

    /**
     * The site's own word on what the application works out for every work — its tags, its fandoms, its pairings and
     * characters as the site writes them: shown first, above the values the user answers on, to answer by.
     */
    ORIGINAL,
}

/** What a number tells of a work, for the card to put it where it decides. */
enum class NumberRole {
    /** How long the work is: its characters, its words. */
    SIZE,

    /** How many people saw it: the views. */
    REACH,

    /** How many people liked it, or how well they rate it. */
    APPROVAL,
}

/** What a text of a work is, for the card to put it where it decides. */
enum class TextRole {
    /** What the work is about: the annotation, the overview — shown first. */
    DESCRIPTION,

    /** What the author adds: the notes, the dedication — shown folded. */
    NOTES,
}

/** How the numbers several items of one work have are one number of the work. */
enum class NumberJoin {
    /** Their mean: the views, the likes of each site. */
    MEAN,

    /** The greatest of them: the size of the work, the fullest of its items telling it (user, 2026-11-16). */
    MAX,

    /**
     * The value they all have, when they agree; when they do not, the middle of the least and the greatest — of a yes
     * (1) or no (0) every site that can say it says, 1 where all say yes, 0 where all say no, 0.5 where some do.
     */
    AGREEMENT,
}

/** How the values of a facet several items of one work have are the work's, as the model reads it. */
enum class ValueJoin {
    /** Every value any of them has: the tags, the characters. */
    ALL,

    /**
     * Of the values listed ([io.github.vlsergey.recommend4me.contenttype.StandardFacet.values]) the one listed first
     * among those they have, the rest left out: the status, finished before in progress before frozen. A value not
     * listed is kept as it is.
     */
    FIRST_LISTED,
}

/** How the model reads a number. */
enum class NumberScale {
    /** A count spread over orders of magnitude — views, likes: its logarithm. */
    LOG,

    /** A number of a fixed range — a rating of 0..5: as it is. */
    LINEAR,
}

class NumberDef(
    val key: String,
    val scale: NumberScale = NumberScale.LOG,
    val feature: Boolean = true,
    /** The list can be sorted by it. */
    val sortable: Boolean = false,
    val shared: String? = null,
    /** What the number tells of the work, for the card to put it where it decides; null — one among the rest. */
    val role: NumberRole? = null,
    /** The list can be limited to the works whose number lies within a range: from so many, up to so many. */
    val filterable: Boolean = false,
    /** The standard number of the content type this one is ([StandardNumber.asNumber]); null — the source's own. */
    val standard: StandardNumber? = null,
    /** How the numbers of the items of one work are one ([shared] by the sites, or of one site's several items). */
    val join: NumberJoin = NumberJoin.MEAN,
)

/**
 * A text of an item: an overview, an annotation, a changelog.
 *
 * Every text with a [block] is encoded by the text encoder and its vector is a block of the model's input under that
 * key: two sources' annotations of one content type share `text:annotation`. A text without one is shown and searched
 * only.
 */
class TextDef(
    val key: String,
    val block: String? = null,
    val searchWeight: Float = 0.5f,
    /** Encoded for the search by meaning even when the model does not read it. */
    val searchByMeaning: Boolean = block != null,
    /** Hidden under a spoiler in the interface until opened. */
    val spoiler: Boolean = false,
    /** What the text is, for the card to put it where it decides; null — a detail, shown folded. */
    val role: TextRole? = null,
)

/**
 * A kind of the user's own actions on the site ([SiteSignals]) and the values of it the interface names ([values], by
 * the value as the source writes it); a value not named is shown as it is. Shown, NEVER READ BY THE MODEL: what the
 * user did with a work — read it, liked it, shelved it, reacted to it, hid it, followed it — is their verdict on it,
 * the very thing the grades teach.
 */
class SignalDef(
    val key: String,
    /** The values named by the interface's words; any other is shown as the source writes it. */
    val values: Set<String> = emptySet(),
    /** The standard signal of the content type this one is ([StandardSignal.asSignal]); null — the source's own. */
    val standard: StandardSignal? = null,
)

/** A setting of a source the user can change in the interface: a cookie, a delay between requests. */
class SettingDef(
    val key: String,
    val kind: SettingKind = SettingKind.TEXT,
    val default: String? = null,
    /** Never sent back to the interface: only whether it is set. */
    val secret: Boolean = false,
    /** It has a hint, the source's word "setting.<key>.hint". */
    val hint: Boolean = false,
)

enum class SettingKind {
    TEXT,
    NUMBER,
}
