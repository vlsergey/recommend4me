package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.api.model.CatalogueOffer as ApiCatalogueOffer
import io.github.vlsergey.recommend4me.api.model.TagDescription
import io.github.vlsergey.recommend4me.api.model.TagEntryInfo
import io.github.vlsergey.recommend4me.api.model.TagGroupKey
import io.github.vlsergey.recommend4me.api.model.TagInfo
import io.github.vlsergey.recommend4me.api.model.TagNameRule
import io.github.vlsergey.recommend4me.api.model.TagRef
import io.github.vlsergey.recommend4me.api.model.TagRelation as ApiTagRelation
import io.github.vlsergey.recommend4me.api.model.TagUniverse
import io.github.vlsergey.recommend4me.api.model.TagVariantInfo
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.universe.FandomRepository
import org.springframework.http.HttpStatus

/* A TAG AS THE API SHOWS IT, to the screens of the tags and of the catalogues alike. */

/** What the tags are read over; refused as not found when no type has free tags. */
fun Tags.requiredScope(): TagScope =
    scope() ?: throw Refusal.NO_SITE_TAGS.refuse(HttpStatus.NOT_FOUND, "No type has site tags")

/** The text of the first of the user's [languages] that has one. */
fun Map<String, String>.inFirstOf(languages: List<String>): String? = languages.firstNotNullOfOrNull { this[it] }

/**
 * The tag as the API shows it, its entries' texts in the first of the user's [languages] that has them, the universe it
 * is of named by the names of the [universes] read ([TagShowing]).
 */
fun NamedTag.toApi(languages: List<String>, universes: Map<String, String>) =
    TagInfo(
        key = stats.key,
        name = name.name,
        rule = TagNameRule.valueOf(name.rule.name),
        explicitName = explicit,
        works = stats.counts.works,
        graded = stats.counts.graded,
        liked = stats.counts.liked,
        variants = stats.variants.values.sortedByDescending { it.uses.works }.map { it.toApi() },
        names = TagNaming.names(stats).map { it.first },
        parents = parents.map { (key, name) -> TagRef(key, name) },
        children = children.map { (key, name) -> TagRef(key, name) },
        catalogueEntries =
            entries.map { b ->
                TagEntryInfo(
                    b.catalogue,
                    b.entry.id,
                    b.entry.url,
                    b.names,
                    b.entry.labels.inFirstOf(languages),
                    b.entry.descriptions.inFirstOf(languages),
                )
            },
        // The sites' words first, then the entries'
        descriptions =
            descriptions.map { d -> TagDescription(d.site.source, d.text, stats.variants[d.site]?.name) } +
                entries.mapNotNull { b ->
                    b.entry.descriptions.inFirstOf(languages)?.let {
                        TagDescription(b.catalogue, it, b.entry.labels.inFirstOf(languages))
                    }
                },
        awaitedDescriptions = awaitedDescriptions,
        ignored = ignored,
        keepsOut = keepsOut,
        catalogueOffers =
            offers.map { o ->
                ApiCatalogueOffer(o.catalogue, TagRef(o.tag, o.name), ApiTagRelation.valueOf(o.relation.name), o.path)
            },
        group = TagGroupKey.forValue(sort.group),
        universes = sort.universes.map { tagUniverse(it, universes) },
        saidBy = sort.agent,
    )

/** A universe a tag is of as the API shows it, with who said it, named by the names of the [universes] read. */
fun tagUniverse(said: TagUniverseSaid, universes: Map<String, String>): TagUniverse {
    val value = FandomRepository.value(said.universe)
    val variants = said.variants.groupBy({ it.source }, { it.tag })
    return TagUniverse(
        value,
        universes[value] ?: value,
        said.byHand,
        variants.keys.toList(),
        said.agent,
        variants.takeIf { it.isNotEmpty() },
    )
}

/** A site's tag of a tag as the API shows it. */
fun TagVariant.toApi() = TagVariantInfo(site.source, site.tag, name, uses.works, uses.graded, uses.liked)
