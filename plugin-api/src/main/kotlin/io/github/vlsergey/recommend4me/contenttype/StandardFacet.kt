package io.github.vlsergey.recommend4me.contenttype

import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.FacetRole
import io.github.vlsergey.recommend4me.source.NumberDef
import io.github.vlsergey.recommend4me.source.NumberJoin
import io.github.vlsergey.recommend4me.source.NumberRole
import io.github.vlsergey.recommend4me.source.NumberScale
import io.github.vlsergey.recommend4me.source.SignalDef
import io.github.vlsergey.recommend4me.source.Told
import io.github.vlsergey.recommend4me.source.ValueJoin

/**
 * A FACET EVERY SOURCE OF A CONTENT TYPE FILLS ALIKE — the author, the status, the tags: one facet for the model, the
 * filters and the card, whichever site a work is from. A source declares its facet as the standard one ([asFacet]) and
 * maps the site's values onto it first of all: of a facet with [values] — the status of a book — only those, by their
 * keys, the application leaving out any other; of a facet without, any value as the site writes it (an author, a tag),
 * the same value of two sites under one key.
 *
 * Its label and the names of its values are words of the interface's standard namespace, by its [key]
 * ([I18nKeys][io.github.vlsergey.recommend4me.i18n.I18nKeys]).
 */
class StandardFacet(
    val key: String,
    /** The only values the facet may have, in their order; null — any. */
    val values: List<StandardValue>? = null,
    val role: FacetRole? = null,
    private val filter: Boolean = false,
    private val onCard: Boolean = false,
    private val names: Boolean = false,
    private val searchWeight: Float = 0f,
    private val suggest: Boolean = false,
    /**
     * Of the layer ([ContentType.layer]): the values are worked out for every work and given to it ([FacetDef.infer]).
     */
    private val infer: Boolean = false,
    /**
     * Of the layer: the standard facet of the sites whose values are this one's examples, by their names
     * ([FacetDef.examplesFrom]).
     */
    val examples: StandardFacet? = null,
    /** A work has one value of it at most ([FacetDef.single]). */
    private val single: Boolean = false,
    /** The user may say the work's values of it are all named ([FacetDef.completable]). */
    private val completable: Boolean = false,
    /**
     * Of the layer: the standard facet of the sites that is their own word on it, shown right above it and not learnt
     * as examples ([FacetDef.originalFacet]).
     */
    val original: StandardFacet? = null,
    /**
     * Its [values] are a scale, in their order — the age rating, from G up: filtered from one to another, not one by
     * one.
     */
    val ordered: Boolean = false,
    /** A work always has one value of it ([FacetDef.required]). */
    private val required: Boolean = false,
    /** How the values the items of one work have are the work's, as the model reads it. */
    val join: ValueJoin = ValueJoin.ALL,
    /** Of the layer: the most values the model gives one work ([FacetDef.most]). */
    private val most: Int? = null,
    /**
     * The model reads it ([FacetDef.feature]); not of what the user did rather than of what the work is — the access
     * the user paid for.
     */
    private val feature: Boolean = true,
    /** The works without a value of it are a line of the filter ([FacetDef.none]), named by the source's word. */
    private val none: Boolean = false,
    /**
     * Of the layer: the site gives the work its value when its [original] lets one alone ([FacetDef.givenByOriginal]).
     */
    private val givenByOriginal: Boolean = false,
) {
    /**
     * The keys of the values of the scale from [from] to [to], both in; every one of a missing end. Of an [ordered]
     * facet.
     */
    fun between(from: String?, to: String?): List<String> {
        val keys = values.orEmpty().map { it.key }
        val lo = from?.let(keys::indexOf)?.takeIf { it >= 0 } ?: 0
        val hi = to?.let(keys::indexOf)?.takeIf { it >= 0 } ?: keys.lastIndex
        return if (lo > hi) emptyList() else keys.subList(lo, hi + 1)
    }

    /** The value of the key; null when the facet has no such value, or takes any. */
    fun value(key: String): StandardValue? = values?.firstOrNull { it.key == key }

    /**
     * The source's facet [key] as this one: its role and use are the standard's; [byName] — the prefix of its keys of
     * values the site gave by their names alone ([FacetDef.byName]); [single] — the site gives a work one value of it
     * at most, whatever other sites give ([FacetDef.single]: ficbook's direction, of AO3 several); [told] — the site
     * does not keep its values, told of what it keeps ([FacetDef.told]: author.today's age ratings, of its "18+").
     */
    fun asFacet(key: String = this.key, byName: String? = null, single: Boolean = this.single, told: Told? = null) =
        FacetDef(
            key,
            filter = filter,
            feature = feature,
            shared = this.key,
            searchWeight = searchWeight,
            onCard = onCard,
            names = names,
            none = none,
            suggest = suggest,
            role = role,
            standard = this,
            single = single,
            completable = completable,
            byName = byName,
            told = told,
        )

    /**
     * This one as a facet of the application's layer over a source: corrected by the user, worked out from
     * [examplesFrom] — the key of the source's own facet of [examples] — and the rest.
     */
    fun asLayerFacet(examplesFrom: String?, originalFacet: String? = examplesFrom) =
        FacetDef(
            key,
            filter = filter,
            shared = key,
            searchWeight = searchWeight,
            onCard = onCard,
            names = names,
            suggest = suggest,
            infer = infer,
            role = role,
            standard = this,
            editable = true,
            examplesFrom = examplesFrom,
            originalFacet = originalFacet,
            single = single,
            completable = completable,
            required = required,
            most = most,
            givenByOriginal = givenByOriginal,
        )
}

/**
 * A value of a [StandardFacet] with a closed list of them, by its stable key. [modelName] is the name the model and the
 * search read it by — one language, whatever the user reads, the texts encoded once; the user is shown it by its key,
 * in the interface's words.
 */
class StandardValue(
    val key: String,
    val modelName: String,
    /**
     * Of a work several sites have, the site's item with this value is the one the work is shown with — its title, its
     * description, its size — before one that says more of it: a finished book's page before an unfinished one's.
     */
    val shownFirst: Boolean = false,
)

/**
 * A NUMBER EVERY SOURCE OF A CONTENT TYPE THAT HAS IT TELLS ALIKE — the chapters of a book: one number for the model
 * and the filters, whichever site a work is from. A source declares its number as the standard one ([asNumber]) under
 * its own key.
 */
class StandardNumber(
    val key: String,
    private val scale: NumberScale = NumberScale.LOG,
    private val sortable: Boolean = false,
    private val filterable: Boolean = false,
    val role: NumberRole? = null,
    private val join: NumberJoin = NumberJoin.MEAN,
) {
    /** The source's number [key] as this one: its scale and use are the standard's. */
    fun asNumber(key: String = this.key) =
        NumberDef(
            key,
            scale,
            sortable = sortable,
            shared = this.key,
            role = role,
            filterable = filterable,
            standard = this,
            join = join,
        )
}

/**
 * A USER'S OWN ACTION ON A SITE EVERY SOURCE OF A CONTENT TYPE TELLS ALIKE — read the work, liked it: one signal for
 * the model and the card, whichever site it was done on. A source sets it under [key] to one of [values], mapping its
 * own marks onto it (a shelf "finished" — read), besides any signal of its own.
 */
class StandardSignal(val key: String, private val values: List<StandardValue>) {
    fun asSignal() = SignalDef(key, values.map { it.key }.toSet(), standard = this)
}
