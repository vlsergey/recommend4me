package io.github.vlsergey.recommend4me.source

import io.github.vlsergey.recommend4me.author.AuthorCandidateRepository
import io.github.vlsergey.recommend4me.author.AuthorListingRepository
import io.github.vlsergey.recommend4me.author.AuthorRepository
import io.github.vlsergey.recommend4me.author.AuthorWorkDates
import io.github.vlsergey.recommend4me.capture.CapturedPageRepository
import io.github.vlsergey.recommend4me.capture.WantedPageRepository
import io.github.vlsergey.recommend4me.character.CharacterEntries
import io.github.vlsergey.recommend4me.character.CharacterMerging
import io.github.vlsergey.recommend4me.character.CharacterNames
import io.github.vlsergey.recommend4me.comparison.ComparisonRepository
import io.github.vlsergey.recommend4me.contenttype.ContentType
import io.github.vlsergey.recommend4me.contenttype.StandardLanguages
import io.github.vlsergey.recommend4me.correction.CorrectionRepository
import io.github.vlsergey.recommend4me.correction.TypeLinkRepository
import io.github.vlsergey.recommend4me.correction.UnknownRepository
import io.github.vlsergey.recommend4me.database.Databases
import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.draft.DictionaryChanges
import io.github.vlsergey.recommend4me.draft.DraftDictionary
import io.github.vlsergey.recommend4me.duplicate.DuplicateRepository
import io.github.vlsergey.recommend4me.folder.DataFolder
import io.github.vlsergey.recommend4me.i18n.I18nKeys
import io.github.vlsergey.recommend4me.interest.InterestRepository
import io.github.vlsergey.recommend4me.item.FacetRelationsTold
import io.github.vlsergey.recommend4me.item.FacetValueWrites
import io.github.vlsergey.recommend4me.item.ItemChanges
import io.github.vlsergey.recommend4me.item.ItemRepository
import io.github.vlsergey.recommend4me.item.NamesKeying
import io.github.vlsergey.recommend4me.item.RemovedItems
import io.github.vlsergey.recommend4me.item.SingleFacets
import io.github.vlsergey.recommend4me.item.SiteItemStages
import io.github.vlsergey.recommend4me.item.SiteItemWriteEvent
import io.github.vlsergey.recommend4me.item.SiteTexts
import io.github.vlsergey.recommend4me.likeness.MarkLikenessRepository
import io.github.vlsergey.recommend4me.manner.GroupTopRepository
import io.github.vlsergey.recommend4me.manner.MannerTops
import io.github.vlsergey.recommend4me.mark.MarkRepository
import io.github.vlsergey.recommend4me.model.AverageWorkRepository
import io.github.vlsergey.recommend4me.model.HeldOutRepository
import io.github.vlsergey.recommend4me.model.ModelAutoChanges
import io.github.vlsergey.recommend4me.model.ModelRepository
import io.github.vlsergey.recommend4me.model.ScoreSweepRepository
import io.github.vlsergey.recommend4me.part.PartRepository
import io.github.vlsergey.recommend4me.picture.PictureFiles
import io.github.vlsergey.recommend4me.picture.PictureRepository
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.preferences.CatalogueRenameRepository
import io.github.vlsergey.recommend4me.rating.RatingRepository
import io.github.vlsergey.recommend4me.review.ReviewRepository
import io.github.vlsergey.recommend4me.review.ReviewVectorRepository
import io.github.vlsergey.recommend4me.search.QueryShiftRepository
import io.github.vlsergey.recommend4me.search.SearchFitRepository
import io.github.vlsergey.recommend4me.search.SearchJudgmentRepository
import io.github.vlsergey.recommend4me.search.SearchScoreRepository
import io.github.vlsergey.recommend4me.search.SearchWeightRepository
import io.github.vlsergey.recommend4me.series.NormalizedSeriesRepository
import io.github.vlsergey.recommend4me.series.SeriesGroups
import io.github.vlsergey.recommend4me.series.SiteSeriesRepository
import io.github.vlsergey.recommend4me.setvector.SetDirectionSettings
import io.github.vlsergey.recommend4me.setvector.SetDirections
import io.github.vlsergey.recommend4me.setvector.SetVectorRepository
import io.github.vlsergey.recommend4me.signal.SignalRepository
import io.github.vlsergey.recommend4me.size.WorkSizeRepository
import io.github.vlsergey.recommend4me.suggestion.FacetInputDates
import io.github.vlsergey.recommend4me.suggestion.SuggestionRepository
import io.github.vlsergey.recommend4me.suggestion.ValueNameRepository
import io.github.vlsergey.recommend4me.tag.TagHierarchy
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.tag.WholeLinks
import io.github.vlsergey.recommend4me.tagtext.TagTextAnswerRepository
import io.github.vlsergey.recommend4me.textvector.TextVectorRepository
import io.github.vlsergey.recommend4me.universe.FandomLikenessRepository
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import io.github.vlsergey.recommend4me.universe.UniverseNames
import io.github.vlsergey.recommend4me.universe.UniverseRepository
import io.github.vlsergey.recommend4me.value.ValueKey
import io.github.vlsergey.recommend4me.value.ValueKinds
import io.github.vlsergey.recommend4me.work.TypeWorks
import io.github.vlsergey.recommend4me.work.WorkGroupChangeEvent
import io.github.vlsergey.recommend4me.work.WorkPairJournal
import io.github.vlsergey.recommend4me.work.WorkRelations
import io.github.vlsergey.recommend4me.work.WorkRepository
import java.nio.file.Path
import java.util.concurrent.locks.ReentrantLock
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component

/** Everything of one source: its plugin, its folder and the repositories over its three database files. */
class SourceStore(
    val source: Source,
    contentType: ContentType,
    /** The source's folder in the data folder: the files of its pictures. */
    folder: Path,
    databases: Databases,
    events: ApplicationEventPublisher,
    /** The user's languages, their first first. */
    languages: List<String>,
) {
    val id: String
        get() = source.id

    val type: String
        get() = source.contentType

    /**
     * What the application knows of the source's items: the source's own schema — the site's word, never corrected —
     * and the application's layer over it, which the user corrects: the universe of fan fiction, the standard facets of
     * the content type worked out for every work.
     */
    val schema: SourceSchema = LayeredSchema.of(source, contentType)

    /**
     * The plugin's facets that are parts of another ([FacetDef.partOf]), by their keys: the facet each is a part of.
     * Kept as the plugin writes them and joined to that facet's own values as they are written
     * ([SourceItemFacets.setFacet]); the application reads that facet alone.
     */
    val facetParts: Map<String, String> = source.schema.facets.mapNotNull { f -> f.partOf?.let { f.key to it } }.toMap()

    private val dbs = databases.of(source.id)

    /**
     * One writer of what the site says at a time: a page the extension sends and a job's or a refresh's download of the
     * same work write the same rows, and a read-then-write of each — or H2's MERGE of two at once — breaks a key. Taken
     * by every write of the source's context, a few milliseconds each; the parsing and the downloading stay outside it.
     */
    val writing = ReentrantLock()

    // What the site says written: told as such, the works of the items changed told by their binding after it
    // ([io.github.vlsergey.recommend4me.work.Works])
    val items =
        ItemRepository(
            dbs.source.dsl,
            SiteTexts.keysOf(source.schema),
            SingleFacets.keysOf(source.schema),
            schema,
        ) { ids ->
            events.publishEvent(SiteItemWriteEvent(source.id, ids.toList()))
        }

    /** When what the index of the list holds of an item last changed. */
    val changes = ItemChanges(dbs.source.dsl)

    /** When the works of the items alone last did each item ([io.github.vlsergey.recommend4me.item.SiteItemStage]). */
    val itemStages = SiteItemStages(dbs.source.dsl)
    val pictures = PictureRepository(dbs.source.dsl)
    val files = PictureFiles(folder)
    // The store of the parts opened as its reviews or its pages are first read ([Databases])
    val reviews by lazy { ReviewRepository(dbs.parts.reviews) }

    /** The vectors of the reviews, every review's own, in the store of the reviews. */
    val reviewVectors by lazy { ReviewVectorRepository(dbs.parts.reviews) }
    val parts = PartRepository(dbs.source.dsl, dbs.parts)

    /** What the pages of the site's series say of them, and the places of the works in them. */
    val series = SiteSeriesRepository(dbs.source.dsl)
    val textVectors = TextVectorRepository(dbs.source.dsl)
    val setVectors = SetVectorRepository(dbs.source.dsl)

    val pages by lazy { CapturedPageRepository(dbs.source.dsl, dbs.parts.pages) }

    /** The requests of the site the source wants the browser to make for it. */
    val wanted = WantedPageRepository(dbs.source.dsl)
    val valueNames = ValueNameRepository(dbs.source.dsl)

    /** The site's names and descriptions of its values in the order of their writing. */
    val valueWrites = FacetValueWrites(dbs.source.dsl)

    /** What the site said of its values between them, waiting to relate them. */
    val relationsTold = FacetRelationsTold(dbs.source.dsl)

    /** The site's keys whose names works still have by the name alone, waiting to be keyed. */
    val namesKeying = NamesKeying(dbs.source.dsl)

    /** The journal of the works removed from the library. */
    val removedItems = RemovedItems(dbs.source.dsl)

    /** The normalized works: the items of every site bound to them. */
    val works = WorkRepository(databases.dictionaries.dsl)

    /**
     * The facets of the layer learnt from the sites' tags by their names: the tags the user merges and names. Made
     * before the answers' repositories, which read an answer on them only of a tag's number.
     */
    val kinds = ValueKinds(schema)

    /** The facets whose values are tags ([ValueKinds.tagFacets]). */
    val tagFacets = kinds.tagFacets

    val corrections = CorrectionRepository(databases.dictionaries.dsl, source.id, works, kinds)

    /** The user's answers on the tags offered by the paragraphs of the works' texts, kept with the corrections. */
    val tagTextAnswers = TagTextAnswerRepository(dbs.corrections.dsl)

    /** The user's word that whether a work has a value is not clear of it — a pairing — kept with the corrections. */
    val unknowns = UnknownRepository(databases.dictionaries.dsl, source.id, works, kinds)

    /** The normalized characters the works' characters and pairings are answered on by, and their entries. */
    val characters = CharacterEntries(databases.dictionaries.dsl)
    val characterNames = CharacterNames(databases.dictionaries.dsl)

    /** The characters merged into others, both kept: shown as their main ones ([CharacterMerging]). */
    val characterMerging = CharacterMerging(databases.dictionaries.dsl)

    val ratings = RatingRepository(databases.dictionaries.dsl, source.id, works)
    val interest = InterestRepository(databases.dictionaries.dsl, source.id, works)
    val marks = MarkRepository(source.id, dbs.ratings.dsl)
    val signals = SignalRepository(dbs.ratings.dsl)

    /** What is worked out of the source's facets, in the model database of its content type. */
    /**
     * The dictionary of universes as the drafts of a few works read it, by their keys
     * ([DraftDictionary][io.github.vlsergey.recommend4me.draft.DraftDictionary]); none of a content type of no
     * universes.
     */
    val draftDictionary: DraftDictionary? =
        if (contentType.universes) DraftDictionary(databases.dictionaries.dsl) else null

    val suggestions = SuggestionRepository(databases.model(source.contentType), source.id)

    /** The dates the models of the source's facets are judged current by ([FacetInputDates]). */
    val facetDates = FacetInputDates(databases.model(source.contentType), source.id)

    /**
     * The names of the layer of universes: the dictionary's of the content type, whatever the source; none for a type
     * without universes.
     */
    private val dictionaryNames =
        if (contentType.universes)
            UniverseNames(
                UniverseRepository(
                    databases.dictionaries.dsl,
                    languages,
                    CatalogueRenameRepository(databases.preferences.dsl),
                )
            )
        else null

    /**
     * What the values [keys] of a facet are shown by: of the layer of universes, as the dictionary names them
     * ([UniverseNames]); of any other facet, as the source does.
     */
    fun names(facet: String, keys: Collection<String>): Map<String, String> =
        names(facet, keys) { items.facetNames(facet, it) }

    /** What the [values] of a facet are shown by ([names]): of a facet of tags, its tags by their numbers. */
    fun namesOfValues(facet: String, values: Collection<ValueKey>): Map<ValueKey, String> {
        if (values.isEmpty()) return emptyMap()
        val named = names(facet, values.map { it.text })
        return values.mapNotNull { v -> named[v.text]?.let { v to it } }.toMap()
    }

    /**
     * What the values [keys] of a facet are shown by, as [names] tells, the source's own names of them given by [own]:
     * of many facets, the source's names of them all read together ([names] of many).
     */
    private fun names(
        facet: String,
        keys: Collection<String>,
        own: (Collection<String>) -> Map<String, String>,
    ): Map<String, String> =
        when {
            keys.isEmpty() -> emptyMap()
            // A language by its code, named as the model reads it ([StandardLanguages])
            StandardLanguages.ofLanguages(facet) ->
                keys.mapNotNull { k -> StandardLanguages.NAMES[k]?.let { k to it } }.toMap()
            facet in tagFacets -> {
                // The tags as the user and every site name them ([TagRepository]); one the user made up, by the source
                val shown = tags.stats.shown(Which.of(keys))
                val rest = keys.filter { it !in shown }
                (if (rest.isEmpty()) emptyMap() else own(rest)) + shown
            }
            else -> dictionaryNames?.of(facet, keys, own) ?: own(keys)
        }

    /**
     * What the values of every facet of [wanted] — facet to keys — are shown by, as [names] tells of one: the source's
     * own names of them read by their keys ([FacetDictionary.facetNames] of many).
     */
    fun names(wanted: Map<String, Collection<String>>): Map<String, Map<String, String>> {
        val own = items.facetNames(wanted.filterValues { it.isNotEmpty() })
        return wanted.mapValues { (facet, keys) ->
            names(facet, keys) { asked -> own[facet].orEmpty().filterKeys { it in asked } }
        }
    }

    /**
     * What the catalogue says of the values [keys] of a facet of universes or characters: value to description; none of
     * any other.
     */
    fun descriptions(facet: String, keys: Collection<ValueKey>): Map<ValueKey, String> =
        if (keys.isEmpty()) emptyMap() else byValues(keys, dictionaryNames?.descriptions(facet, keys.map { it.text }))

    /**
     * Every name the catalogue knows the values [keys] of a facet of characters by, for a search by any of them: key to
     * names; none of any other facet.
     */
    fun allNames(facet: String, keys: Collection<ValueKey>): Map<ValueKey, List<String>> =
        if (keys.isEmpty()) emptyMap() else byValues(keys, dictionaryNames?.allNames(facet, keys.map { it.text }))

    /**
     * The key of the words the value [key] of a facet is SHOWN by, when it is a value of the application's own — a
     * standard value ("standard:facet.status.value.finished"), an original character ("standard:character.oc-female": a
     * normalized character, by its type — a site's own value "1" is its word, shown by its name); null of any other,
     * shown by its name. Its name ([names]) keeps one language all the same: the model and the search read it.
     */
    fun nameKey(facet: String, key: ValueKey): String? =
        schema.facet(facet)?.let { I18nKeys.standardValue(it, key.text) }
            ?: (key as? ValueKey.Character)?.let(UniverseFacet::originalCharacterKey)
            ?: languageKey(facet, key.text)

    /**
     * Of a language of the layer or of a site, the key it is shown by in the interface's language
     * ([I18nKeys.language]).
     */
    private fun languageKey(facet: String, key: String): String? {
        val standard = schema.facet(facet)?.standard ?: return null
        val language = StandardLanguages.ofLanguages(standard.key) || standard === StandardLanguages.LANGUAGE
        return if (language && key in StandardLanguages.NAMES) I18nKeys.language(key) else null
    }

    /**
     * The user's word on the sites' free tags of the content type: merged, named, told apart — every source's alike.
     */
    val tags = TagRepository(databases.dictionaries.dsl)

    /** The normalized authors: the authors of every site bound to them. */
    val authors =
        AuthorRepository(databases.dictionaries.dsl) { gone ->
            events.publishEvent(WorkGroupChangeEvent(contentType.id, goneAuthors = listOfNotNull(gone)))
        }

    /**
     * The facets of one value ([FacetDef.single][io.github.vlsergey.recommend4me.source.FacetDef.single]): a value the
     * user added takes the place of every other.
     */
    val singleFacets: Set<String> = schema.facets.filter { it.single }.map { it.key }.toSet()

    /**
     * The tags under other tags of every facet of tags that has any: facet to its hierarchy, its links read by their
     * keys as the reading that asks for it asks for them ([KeyedLinks]), never every link.
     */
    fun hierarchies(): Map<String, TagHierarchy> = hierarchiesOf(tagFacets, TagHierarchy(tags.relations.keyed()))

    /**
     * The links of the tags under others of every facet of tags that has any, every link read at once: of a model
     * fitted on every work, whose fingerprint is of every link ([WholeLinks.signature]).
     */
    fun wholeLinks(reads: WholeReads): Map<String, WholeLinks> {
        val links = WholeLinks(tags.relations.parents(Which.every(reads)))
        return if (tagFacets.isEmpty() || links.empty) emptyMap() else tagFacets.associateWith { links }
    }

    /** The tags the user ignores of every facet of tags that has any, read now: facet to the tags. */
    fun ignoredTags(): Map<String, Set<ValueKey>> =
        tags.ignoring
            .tags()
            .mapNotNullTo(HashSet()) { key -> TagRepository.idOf(key)?.let(ValueKey::Tag) }
            .takeIf { it.isNotEmpty() }
            ?.let { ignored -> tagFacets.associateWith { ignored } }
            .orEmpty()

    /** The source database, for the source's own tables. */
    val sourceDsl = dbs.source.dsl
}

/** Everything of one content type: its sources, the links across them, what is learnt. */
class TypeStore(
    val type: ContentType,
    val sources: List<SourceStore>,
    databases: Databases,
    languages: List<String>,
    events: ApplicationEventPublisher,
    /** The directions of the type's sets as the configuration keeps them, of the encoders in use. */
    val setDirections: SetDirections,
) {
    val id: String
        get() = type.id

    /** Told of the user's every word that puts two items one work or two: the works of both. */
    private val regrouped = { works: Collection<Long> ->
        events.publishEvent(WorkGroupChangeEvent(type.id, works = works.distinct()))
    }

    /** The normalized works of the type's items. */
    val works = TypeWorks(WorkRepository(databases.dictionaries.dsl, events), sources.map { it.id })

    /** The normalized series of the type's works. */
    val series = NormalizedSeriesRepository(databases.dictionaries.dsl, type.id)

    /** The works the user said to be one series. */
    val seriesGroups =
        SeriesGroups(databases.dictionaries.dsl) { works ->
            events.publishEvent(WorkGroupChangeEvent(type.id, works = works.distinct()))
        }

    val links =
        TypeLinkRepository(
            WorkRepository(databases.dictionaries.dsl, events),
            WorkPairJournal(databases.dictionaries.dsl),
            sources.map { it.id },
            sources.flatMapTo(HashSet()) { it.singleFacets },
            seriesGroups,
            regrouped,
        )
    val universes =
        UniverseRepository(databases.dictionaries.dsl, languages, CatalogueRenameRepository(databases.preferences.dsl))
    val searchJudgments = SearchJudgmentRepository(databases.preferences.dsl, sources.map { it.id })
    val tags = TagRepository(databases.dictionaries.dsl)

    val authors =
        AuthorRepository(databases.dictionaries.dsl) { gone ->
            events.publishEvent(WorkGroupChangeEvent(type.id, goneAuthors = listOfNotNull(gone)))
        }

    val models = ModelRepository(databases.model(type.id))

    /** The average work as the last sweep of the scores counted it: what a training reads instead of every work. */
    val averageWork = AverageWorkRepository(databases.model(type.id))

    /** Where the sweep of the scores over every work stands. */
    val sweep = ScoreSweepRepository(databases.model(type.id))
    val heldOut = HeldOutRepository(databases.model(type.id))

    /** The tops of the words of the type's works and of its languages ([MannerTops]). */
    val mannerTops: MannerTops = databases.type(type.id).manners

    /** The tops of the words of the normalized authors and series, kept on them. */
    val groupTops = GroupTopRepository(databases.dictionaries.dsl)

    /** The likeness of the names of the sites' fandoms learnt of the user's word on the universes. */
    val fandomLikeness = FandomLikenessRepository(databases.model(type.id))

    /** The changes of no word of the user's counted beside the models of the grades and of the fields. */
    val autoChanges = ModelAutoChanges(databases.model(type.id))

    val likeness = MarkLikenessRepository(databases.model(type.id))
    val searchScores = SearchScoreRepository(databases.model(type.id))
    val searchWeights = SearchWeightRepository(databases.model(type.id))

    /** How the search last learnt of the user's judgments, its quality measured so. */
    val searchFit = SearchFitRepository(databases.model(type.id))
    val searchShift = QueryShiftRepository(databases.model(type.id))

    /** The comparisons of the page of the models last started, as it shows them. */
    val comparisons = ComparisonRepository(databases.model(type.id))
    val duplicates = DuplicateRepository(databases.type(type.id).workDuplicates)

    /** The pairs of authors the last search of the authors' duplicates found. */
    val authorCandidates = AuthorCandidateRepository(databases.type(type.id).authorDuplicates)

    /** The authors of works the last search of the authors' duplicates read. */
    val authorListing = AuthorListingRepository(databases.model(type.id))
    val sizes = WorkSizeRepository(databases.model(type.id))

    fun source(id: String): SourceStore? = sources.firstOrNull { it.id == id }
}

/** The stores of every source and content type. */
@Component
class Stores(
    plugins: Plugins,
    databases: Databases,
    folder: DataFolder,
    events: ApplicationEventPublisher,
    /** The user's languages, their first first: what the texts of the dictionaries are shown in. */
    @Value("\${recommend4me.languages:ru,en}") languages: List<String>,
    /** The directions of the sets of every type, constants of the application. */
    setDirections: SetDirectionSettings,
) {

    val sources: List<SourceStore> =
        plugins.sources.map {
            SourceStore(it, plugins.type(it.contentType)!!, folder.source(it.id), databases, events, languages)
        }

    val types: List<TypeStore> =
        plugins.types.map { t ->
            TypeStore(
                t,
                sources.filter { it.type == t.id },
                databases,
                languages,
                events,
                SetDirections(t.id, setDirections, plugins),
            )
        }

    fun source(id: String): SourceStore? = sources.firstOrNull { it.id == id }

    fun type(id: String): TypeStore? = types.firstOrNull { it.id == id }

    fun typeOf(sourceId: String): TypeStore = types.first { t -> t.sources.any { it.id == sourceId } }

    /** The journal of the changes of the dictionaries the works are drafted by, of every type. */
    val dictionaryChanges = DictionaryChanges(databases.dictionaries.dsl)

    /** When the lists of the normalized authors' works changed and their manners were made, of every type. */
    val authorWorks = AuthorWorkDates(databases.dictionaries.dsl)

    /** What the user said of two works between them, of every type: what of it waits to be checked. */
    val workRelations = WorkRelations(databases.dictionaries.dsl)
}

/** One tree of tags for every one of the facets of tags [tagFacets]; none when no tag is under another. */
internal fun hierarchiesOf(tagFacets: Set<String>, tree: TagHierarchy): Map<String, TagHierarchy> =
    if (tagFacets.isEmpty() || tree.empty) emptyMap() else tagFacets.associateWith { tree }

/** What [said] of the values [keys] by their texts, by the values. */
private fun <T> byValues(keys: Collection<ValueKey>, said: Map<String, T>?): Map<ValueKey, T> =
    if (said.isNullOrEmpty()) emptyMap() else keys.mapNotNull { k -> said[k.text]?.let { k to it } }.toMap()
