package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.api.model.ContributionGroup as ApiContributionGroup
import io.github.vlsergey.recommend4me.api.model.FacetRole as ApiFacetRole
import io.github.vlsergey.recommend4me.api.model.FeatureContribution
import io.github.vlsergey.recommend4me.api.model.ItemDetails
import io.github.vlsergey.recommend4me.api.model.ItemFacet
import io.github.vlsergey.recommend4me.api.model.ItemSummary
import io.github.vlsergey.recommend4me.api.model.NumberValue
import io.github.vlsergey.recommend4me.api.model.PartInfo
import io.github.vlsergey.recommend4me.api.model.PictureInfo
import io.github.vlsergey.recommend4me.api.model.RatingRecord
import io.github.vlsergey.recommend4me.api.model.RelatedWorks
import io.github.vlsergey.recommend4me.api.model.ReviewInfo
import io.github.vlsergey.recommend4me.api.model.SeriesDetails
import io.github.vlsergey.recommend4me.api.model.TextValue
import io.github.vlsergey.recommend4me.api.model.WorkRelation
import io.github.vlsergey.recommend4me.api.model.WorkSite
import io.github.vlsergey.recommend4me.correction.Corrected
import io.github.vlsergey.recommend4me.correction.FacetCorrection
import io.github.vlsergey.recommend4me.correction.TypeLinkRepository
import io.github.vlsergey.recommend4me.i18n.I18nKeys
import io.github.vlsergey.recommend4me.model.ContributionGroup
import io.github.vlsergey.recommend4me.model.Details
import io.github.vlsergey.recommend4me.model.Explanations
import io.github.vlsergey.recommend4me.model.LabelledContribution
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.series.SeriesViews
import io.github.vlsergey.recommend4me.series.seriesFacetOf
import io.github.vlsergey.recommend4me.source.FacetRole
import io.github.vlsergey.recommend4me.source.NumberJoin
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.source.TypeStore
import io.github.vlsergey.recommend4me.source.downloadsPages
import io.github.vlsergey.recommend4me.suggestion.ModelValues
import io.github.vlsergey.recommend4me.text.TextForm
import io.github.vlsergey.recommend4me.value.ValueKey
import io.github.vlsergey.recommend4me.work.ReadingPart
import io.github.vlsergey.recommend4me.work.SeriesBook
import io.github.vlsergey.recommend4me.work.WorkClusters
import io.github.vlsergey.recommend4me.work.WorkEdition
import io.github.vlsergey.recommend4me.work.Works
import java.time.ZoneOffset
import org.springframework.stereotype.Component

fun LabelledContribution.toApi() =
    FeatureContribution(
        feature = contribution.feature,
        labelKey = label.labelKey,
        value = label.value,
        valueKey = label.valueKey,
        contribution = contribution.contribution,
        present = contribution.present,
    )

fun ContributionGroup.toApi(withFeatures: Boolean = true) =
    ApiContributionGroup(
        part = part,
        labelKey = labelKey,
        contribution = contribution,
        features = if (withFeatures) features.map { it.toApi() } else emptyList(),
    )

/**
 * The texts of an item of the [store] as shown, as its site gives them ([texts]): a facet's own line as the site writes
 * it is shown with the facet, not among the texts.
 */
private fun textValues(store: SourceStore, texts: Map<String, String>): List<TextValue> {
    val originals = store.schema.facets.mapNotNull { it.original }.toSet()
    return store.schema.texts
        .filter { it.key !in originals }
        .mapNotNull { def ->
            texts[def.key]?.let {
                TextValue(def.key, I18nKeys.textLabel(store.id, def.key), it, def.spoiler)
            }
        }
}

/**
 * The numbers of an item of the [store] as shown, as its site gives them ([numbers]). A number its sites join by their
 * agreement is a yes or a no ([NumberJoin.AGREEMENT]), told so.
 */
private fun numberValues(store: SourceStore, numbers: Map<String, Double>): List<NumberValue> {
    return store.schema.numbers.mapNotNull { def ->
        numbers[def.key]?.let {
            NumberValue(def.key, I18nKeys.numberLabel(store.id, def), it, def.join == NumberJoin.AGREEMENT)
        }
    }
}

/**
 * THE WORK AS ITS SITES AND THE USER SAY IT, read of the databases alone, no model run: the screen of a work shows it
 * at once, and what the models make of it — its facets, its prediction — as each is made apart ([ItemModelsReader]).
 */
@Component
class ItemDetailsReader(
    private val stores: Stores,
    private val plugins: Plugins,
    private val cards: ItemCards,
    private val values: WorkValueReader,
    private val explanations: Explanations,
    private val works: Works,
    private val series: SeriesViews,
    private val lines: WorkLines,
) {
    /** A reader needs the edition and its place in the series, without a card or the other works of its authors. */
    internal fun edition(key: ItemKey): WorkEdition? {
        val store = stores.source(key.source)
        val head = store?.items?.find(key.id) ?: return null
        val type = stores.typeOf(key.source)
        val clusters = works.ofKeys(type, listOf(key))
        val sites =
            clusters.fullestFirst(key).filter { it == key || type.source(it.source)?.items?.exists(it.id) == true }
        val texts = textValues(store, store.items.texts(key.id, TextForm.ORIGINAL))
        return WorkEdition(
            head.title,
            sites,
            texts.filter { it.key == "annotation" || it.key == "notes" }.map { it.content },
            partsShown(store, key).map { ReadingPart(it.partId, it.title, it.hasText) },
            series.readingOrder(type, clusters.members(key)).map { entry ->
                val work = entry.work
                SeriesBook(
                    ItemKey(work.source, work.item),
                    work.title,
                    entry.places.associate { it.source to it.position },
                )
            },
        )
    }

    /** The work of [key] as its screen shows it at once: its card as the list shows it, and all the rest of it. */
    fun read(key: ItemKey): ItemDetails? =
        stores.source(key.source)?.let { store ->
            val type = stores.typeOf(key.source)
            val clusters = works.ofKeys(type, listOf(key))
            // The card as the list shows it: the prediction the list keeps, the values it keeps given
            cards.cards(type, listOf(key), clusters = clusters).firstOrNull()?.let { summary ->
                details(store, type, key, summary, clusters)
            }
        }

    /**
     * The facets of the work of [key] as its screen shows them — the site's values, the drafts, the user's answers, the
     * model's chances made now — and nothing else of it, of the normalized works [clusters] read already: what two
     * works are compared by ([DuplicatePages.pair] [io.github.vlsergey.recommend4me.duplicate.DuplicatePages.pair]).
     * Null of no such item.
     */
    fun facetsOf(key: ItemKey, clusters: WorkClusters): List<ItemFacet>? {
        val store = stores.source(key.source) ?: return null
        val type = stores.typeOf(key.source)
        val members = values.membersRead(type, clusters.members(key), null)
        val corrections = store.corrections.facetsOf(key.id)
        val work = values.ofWork(type, clusters, key, store.items.facets(key.id), members.chances[key], read = members)
        return values.facets(store, work, corrections, valueNamesOf(store, work, corrections)) { true }
    }

    /** Everything the screen shows at once of the item [key] of the [store], of its card [summary]. */
    private fun details(
        store: SourceStore,
        type: TypeStore,
        key: ItemKey,
        summary: ItemSummary,
        clusters: WorkClusters,
    ): ItemDetails {
        // The item's own values with the user's word on them: whose works the other works of its authors are
        val authors =
            Corrected.facets(store.kinds.keysOf(store.items.facets(key.id)), store.corrections.facetsOf(key.id))
        val newest = explanations.unexplained(key)
        val ownSeries = series.ofWork(type, clusters.members(key))
        return ItemDetails(
            summary = summary,
            texts = textValues(store, store.items.texts(key.id, TextForm.ORIGINAL)),
            allNumbers = numberValues(store, store.items.numbers(key.id)),
            ratings = ratings(type, key),
            reviews = reviewsShown(store, key, newest),
            reviewCount = store.reviews.countOf(key.id),
            pictures = picturesShown(store, key, newest, plugins.imageEncoder()?.id),
            parts = partsShown(store, key),
            canRefresh = store.source.downloadsPages,
            related = related(type, store, key, authors, ownSeries),
            series = ownSeries,
            sites = sites(type, clusters.fullestFirst(key), ownSeries),
            relations = relations(type, clusters.members(key)),
        )
    }

    /**
     * What each item of a work says of it, the [members] in their order — the one that says the most first
     * ([WorkClusters.fullestFirst]) — each with its series of its site and its number there, of the work's normalized
     * [series].
     */
    private fun sites(type: TypeStore, members: List<ItemKey>, series: SeriesDetails?): List<WorkSite> {
        val encoder = plugins.imageEncoder()?.id
        return members.mapNotNull { m ->
            val s = type.source(m.source) ?: return@mapNotNull null
            val head = s.items.find(m.id) ?: return@mapNotNull null
            val had = s.items.facets(m.id)
            val authors =
                s.schema.facets
                    .firstOrNull { it.role == FacetRole.AUTHOR }
                    ?.key
                    ?.let { facet ->
                        val keys = had[facet].orEmpty()
                        val names = s.names(facet, keys)
                        keys.map { names[it] ?: it }
                    }
                    .orEmpty()
            val siteSeries =
                seriesFacetOf(s)
                    ?.let { facet -> had[facet]?.firstOrNull() }
                    ?.let { value ->
                        series?.sites?.firstOrNull { it.source == m.source && it.key == value }
                    }
            WorkSite(
                source = m.source,
                item = m.id,
                title = head.title,
                url = head.url,
                authors = authors,
                facets = siteFacets(s, had),
                texts = textValues(s, s.items.texts(m.id, TextForm.ORIGINAL)),
                numbers = numberValues(s, s.items.numbers(m.id)),
                reviewCount = s.reviews.countOf(m.id),
                pictureCount = s.pictures.ofItem(m.id, encoder).size,
                // The chapters the site has now: those taken off it are not counted
                partCount = s.parts.ofItem(m.id).count { it.takenOffAt == null },
                canRefresh = s.source.downloadsPages,
                unavailable = head.pageStatus,
                series = siteSeries,
                seriesPosition =
                    siteSeries?.let { own ->
                        series
                            ?.works
                            ?.firstOrNull { w -> ItemKey(w.work.source, w.work.item) in members }
                            ?.places
                            ?.firstOrNull { it.source == own.source }
                            ?.position
                    },
            )
        }
    }

    /** The works the user said to be related to the work of the [members]: every item of them. */
    private fun relations(type: TypeStore, members: List<ItemKey>): List<WorkRelation> {
        val own = members.toSet()
        return type.links
            .relations()
            .entries
            .filter { it.value != TypeLinkRepository.SERIES }
            .mapNotNull { (pair, kind) ->
                val other =
                    when {
                        pair.first in own -> pair.second
                        pair.second in own -> pair.first
                        else -> return@mapNotNull null
                    }
                val s = type.source(other.source) ?: return@mapNotNull null
                val head = s.items.find(other.id) ?: return@mapNotNull null
                WorkRelation(
                    other.source,
                    other.id,
                    head.title,
                    head.url,
                    WorkRelation.Kind.valueOf(kind),
                )
            }
            .distinctBy { it.source to it.item }
    }

    /**
     * The other works of the people who made the work — the facet of the role AUTHOR — in the same source, with the
     * user's grades: how the user liked their works before tells of this one. A work of its normalized [series] is not
     * shown again under its author.
     */
    private fun related(
        type: TypeStore,
        store: SourceStore,
        key: ItemKey,
        values: Map<String, List<ValueKey>>,
        series: SeriesDetails?,
    ): List<RelatedWorks> {
        val defs = store.schema.facets.filter { it.role == FacetRole.AUTHOR }
        if (defs.isEmpty()) return emptyList()
        val shown = series?.works.orEmpty().filter { it.work.source == store.id }.mapTo(HashSet()) { it.work.item }
        return defs.flatMap { def ->
            val keys = values[def.key].orEmpty()
            val names = store.namesOfValues(def.key, keys)
            val bySite = store.items.itemsWith(def.key, keys.map { it.text })
            // The user's answers on these values alone: who else the user said is of them, or is not
            val own = store.corrections.onValues.facetsWith(def.key, keys)
            keys.mapNotNull { value ->
                val removed = own.filter { it.key == value && !it.added }.map { it.itemId }.toSet()
                val ids =
                    (bySite[value.text].orEmpty() + own.filter { it.key == value && it.added }.map { it.itemId })
                        .distinct()
                        .filter { it != key.id && it !in removed && it !in shown }
                if (ids.isEmpty()) return@mapNotNull null
                shown += ids
                val items =
                    lines.of(type, store, ids).values.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
                // A value the user added is named as they wrote it
                val name =
                    names[value]
                        ?: own.firstNotNullOfOrNull { c -> c.name.takeIf { c.key == value && c.added } }
                        ?: value.text
                RelatedWorks(
                    facet = def.key,
                    labelKey = I18nKeys.facetLabel(store.id, def),
                    role = ApiFacetRole.AUTHOR,
                    value = value.text,
                    name = name,
                    items = items,
                )
            }
        }
    }

    /** The grades of the work [key] is of as they were given, newest first. */
    fun ratings(type: TypeStore, key: ItemKey): List<RatingRecord> =
        type.source(key.source)?.ratings?.given(key.id).orEmpty().map {
            RatingRecord(
                source = it.key.source,
                item = it.key.id,
                version = it.version,
                grade = it.grade,
                ratedAt = it.ratedAt.atOffset(ZoneOffset.UTC),
                current = it.current,
            )
        }
}

/** The names of every value of every facet the [work] is shown with: the site's, those answered on, the model's. */
internal fun valueNamesOf(
    store: SourceStore,
    work: WorkValues,
    corrections: List<FacetCorrection>,
): Map<String, Map<ValueKey, String>> =
    store.schema.facets.associate { def ->
        def.key to
            store.namesOfValues(
                def.key,
                work.site[def.key].orEmpty() +
                    corrections.filter { it.facet == def.key }.map { it.key } +
                    ModelValues.named(work.chances?.get(def.key)),
            )
    }

/** The reviews of the item [key], each with what it moves the [model] by and the user's mark of it. */
internal fun reviewsShown(store: SourceStore, key: ItemKey, model: Details): List<ReviewInfo> {
    val reviewMarks = store.marks.reviewMarksOf(key.id)
    return model.reviews.map { (r, influence) ->
        ReviewInfo(
            reviewId = r.reviewId,
            content = r.content,
            author = r.author,
            stars = r.stars,
            postedAt = r.postedAt?.atOffset(ZoneOffset.UTC),
            influence = influence,
            mark = reviewMarks[r.reviewId],
        )
    }
}

/** The pictures of the item [key] of the images' [encoder], each with what it moves the [model] by and its mark. */
internal fun picturesShown(store: SourceStore, key: ItemKey, model: Details, encoder: String?): List<PictureInfo> {
    val pictureMarks = store.marks.pictureMarksOf(key.id)
    return store.pictures.ofItem(key.id, encoder).map { p ->
        PictureInfo(
            position = p.position,
            hasFull = p.fullFile != null,
            analyzed = p.analyzed,
            mark = pictureMarks.firstOrNull { it.position == p.position && it.url == p.url }?.mark,
            influence = model.pictures[p.position],
            error = p.error,
        )
    }
}

/** The parts of the item [key]. */
internal fun partsShown(store: SourceStore, key: ItemKey): List<PartInfo> =
    store.parts.ofItem(key.id).map {
        PartInfo(
            it.partId,
            it.position,
            it.hasText,
            it.title,
            it.publishedAt?.atOffset(ZoneOffset.UTC),
            it.takenOffAt?.atOffset(ZoneOffset.UTC),
        )
    }
