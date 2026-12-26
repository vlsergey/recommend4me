package io.github.vlsergey.recommend4me.database

import db.dictionaries.FandomSourceFile
import db.dictionaries.LanguageSourceFile
import db.dictionaries.ListedType
import db.dictionaries.RenamesBeforeV6
import db.dictionaries.SeriesSourceFile
import db.dictionaries.SourceFile
import db.dictionaries.SourceTexts
import db.dictionaries.TypeTexts
import db.dictionaries.V101__works_listed_dated
import db.dictionaries.V104__group_manners_dated
import db.dictionaries.V34__different_in_series_taken_back
import db.dictionaries.V45__normalized_series_made
import db.dictionaries.V51__work_word_tops_made
import db.dictionaries.V53__work_word_lengths_counted
import db.dictionaries.V54__group_word_tops_made_with_lengths
import db.dictionaries.V56__work_text_counts_counted
import db.dictionaries.V57__group_word_tops_made_with_text_counts
import db.dictionaries.V61__series_alone_sites_counted
import db.dictionaries.V64__answers_on_merged_universes_moved
import db.dictionaries.V68__item_word_tops_made
import db.dictionaries.V69__item_word_tops_cut
import db.dictionaries.V84__tag_answers_on_words_moved
import db.dictionaries.V86__normalized_characters_made
import db.dictionaries.V87__character_answers_numbered
import db.dictionaries.V89__character_versions_parted
import db.dictionaries.V92__work_languages_told
import db.dictionaries.V93__work_languages_told_again
import db.dictionaries.V94__work_languages_told_of_prose
import db.dictionaries.V98__normalized_character_universes_made
import db.plugin.PluginCodeMigration
import db.source.V19__parts_out_of_database
import db.source.V26__item_text_size_filled
import db.source.V28__item_text_classes_filled
import db.source.V53__texts_not_encoded_dropped
import db.source.V58__reviews_out_of_database
import db.source.V60__reviews_into_parts
import db.source.V61__pages_out_of_database
import db.source.V65__title_vectors_dropped
import db.source.V76__items_listed_dated
import db.source.V79__value_encoding_dated
import db.source.V86__full_text_vectors_factored
import db.source.V94__captured_page_keys_filled
import io.github.vlsergey.recommend4me.background.Background
import io.github.vlsergey.recommend4me.folder.DataFolder
import io.github.vlsergey.recommend4me.fulltext.FullTextCentres
import io.github.vlsergey.recommend4me.item.SiteTexts
import io.github.vlsergey.recommend4me.manner.MannerTops
import io.github.vlsergey.recommend4me.model.FeatureNames
import io.github.vlsergey.recommend4me.part.PartStore
import io.github.vlsergey.recommend4me.plugin.PluginDatabase
import io.github.vlsergey.recommend4me.plugin.PluginDatabases
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.search.SearchDocuments
import io.github.vlsergey.recommend4me.source.FacetRole
import io.github.vlsergey.recommend4me.source.LayeredSchema
import io.github.vlsergey.recommend4me.task.Tasks
import io.github.vlsergey.recommend4me.task.TasksStop
import io.github.vlsergey.recommend4me.textvector.TextVectors
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import org.jooq.DSLContext
import org.springframework.beans.factory.DisposableBean
import org.springframework.beans.factory.ObjectProvider
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component

/**
 * The three files of a source: what the site says, the user's answers on the paragraphs of its texts, the user's marks
 * of its pictures and reviews; and, outside the database, the store of the texts of its parts and their vectors, and of
 * its reviews and theirs ([PartStore]).
 */
class SourceDatabases(val source: Database, val corrections: Database, val ratings: Database, val parts: PartStore)

/**
 * The files of a content type: what is learnt, the stores of the searches of its works' duplicates and of its authors',
 * and the tops of the words of its works ([MannerTops]).
 */
class TypeDatabases(
    val model: Database,
    val workDuplicates: DuckDatabase,
    val authorDuplicates: DuckDatabase,
    val manners: MannerTops,
)

/**
 * Every database file of every source and content type, and of every plugin that keeps one of its own
 * ([PluginDatabases]), opened and migrated on start — in the tests as they are first asked of — and held open until the
 * end: an open file is a pool of connections, not a copy of its data.
 */
@Component
class Databases(
    folder: DataFolder,
    plugins: Plugins,
    pluginDatabases: ObjectProvider<PluginDatabase>,
    private val tasks: Tasks,
    /**
     * The files of the sources, of the content types and of the plugins opened as they are first asked of, not on
     * start: the tests' (owner, 2026-12-12), of 35 sites and a dozen types of which a scenario reads one or two.
     */
    @Value("\${recommend4me.databases.when-asked:false}") whenAsked: Boolean,
    /** The user's languages, their first first: the names of the universes' characters made by a migration in them. */
    @Value("\${recommend4me.languages:ru,en}") languages: List<String>,
    /**
     * The centres of the sites' full-text vectors, of the configuration of their plugins: what a migration makes by.
     */
    centres: FullTextCentres,
    /** What a migration's computation runs side by side on. */
    background: Background,
) : DisposableBean, PluginDatabases {

    /**
     * The user's preferences, every content type's: the names the user gives the entities of a catalogue, the user's
     * word on what a search found. Opened first: the dictionaries give theirs to it.
     */
    val preferences = Database("preferences", DataFolder.database(folder.root, "preferences"), "preferences")

    /**
     * The user's dictionaries, common to every content type: the tags of every site as the user merges and names them,
     * the universes, and the normalized works with what the user said of them.
     */
    /** Every content type, its sources and the index of its list, as the migrations of the list's places read them. */
    private val listedTypes =
        plugins.types.map { t ->
            ListedType(
                t.id,
                plugins.sources.filter { it.contentType == t.id }.map { it.id },
                folder.type(t.id).resolve(LIST_INDEX),
            )
        }

    /** Every content type's sources and their files of texts, as the migration counting the tops reads them. */
    private val typeTexts =
        plugins.types.map { t ->
            TypeTexts(
                t.id,
                folder.type(t.id),
                plugins.sources
                    .filter { it.contentType == t.id }
                    .map { SourceTexts(it.id, folder.source(it.id).resolve("source"), folder.source(it.id)) },
            )
        }

    /** Every source's files a work's language is told of, with the field it is answered on in. */
    private val languageSources =
        plugins.sources.mapNotNull { s ->
            // The schema with the application's layer: the field of the language is of the layer
            val schema = LayeredSchema.of(s, plugins.types.first { it.id == s.contentType })
            val field = SearchDocuments.languageField(schema)?.let { schema.facet(it) } ?: return@mapNotNull null
            LanguageSourceFile(
                s.id,
                folder.source(s.id).resolve("source"),
                folder.source(s.id),
                // Its prose alone: a line of names, a link tell no language
                schema.texts.filter { it.role != null }.map { SiteTexts.columnOf(it.key) },
                field.key,
                FeatureNames.facetId(s, field),
                folder.type(s.contentType),
            )
        }

    val dictionaries =
        Database(
            "dictionaries",
            DataFolder.database(folder.root, "dictionaries"),
            "dictionaries",
            code =
                listOf(
                    // A migration done once and nothing now, kept by its number
                    V34__different_in_series_taken_back(),
                    // The normalized series made of every source's series of its items, read of their files
                    V45__normalized_series_made(
                        plugins.sources.map {
                            SourceFile(it.id, it.contentType, folder.source(it.id).resolve("source"))
                        }
                    ),
                    // Migrations done once and nothing now, kept by their numbers
                    V51__work_word_tops_made(),
                    V53__work_word_lengths_counted(),
                    V54__group_word_tops_made_with_lengths(),
                    V56__work_text_counts_counted(),
                    V57__group_word_tops_made_with_text_counts(),
                    // How many sites of every series have works of their own, of the items of the series of every site
                    V61__series_alone_sites_counted(
                        plugins.sources.mapNotNull { s ->
                            s.schema.facets
                                .firstOrNull { it.role == FacetRole.SERIES }
                                ?.let { SeriesSourceFile(s.id, folder.source(s.id).resolve("source"), it.key) }
                        }
                    ),
                    // The user's answers on the universes merged away before a merge moved them, moved to the universes
                    // the sites' fandoms of their works are bound to now
                    V64__answers_on_merged_universes_moved(
                        plugins.sources.mapNotNull { s ->
                            s.schema.facets
                                .firstOrNull { it.standard === UniverseFacets.FANDOM_FACET }
                                ?.let { FandomSourceFile(s.id, folder.source(s.id).resolve("source"), it.key) }
                        }
                    ),
                    // The tops of the words kept of the sites' items, not of the normalized works: counted anew of
                    // the texts of the sources' stores
                    V68__item_word_tops_made(typeTexts),
                    // The tops of the sites' items cut to the words a text's top keeps now, the languages counted anew
                    V69__item_word_tops_cut(typeTexts),
                    // The user's answers on the tags given by a word moved to the normative tag of that word
                    V84__tag_answers_on_words_moved(),
                    // The normalized characters made of every entry of the catalogues' characters, the names the user
                    // gave them read of the preferences
                    V86__normalized_characters_made(preferences.dsl),
                    // The user's answers on the characters and the pairings by the numbers of the normalized characters
                    V87__character_answers_numbered(),
                    // The characters V88 merged by what they are based on parted again, as the backup before it has
                    // them, read of the data folder
                    V89__character_versions_parted(folder.root),
                    // Migrations done once and nothing now, kept by their numbers
                    V92__work_languages_told(),
                    V93__work_languages_told_again(),
                    // The language of every work told of its prose, the answers told before of no prose told again,
                    // read of the sources' files and the indexes of the lists
                    V94__work_languages_told_of_prose(languageSources),
                    // The normalized characters of every universe whose characters are read made, and their names, in
                    // the user's languages, the names the user gave them read of the preferences
                    V98__normalized_character_universes_made(preferences.dsl, languages),
                    // The works dated as the index of the list of their type wrote them, and the changes of the
                    // dictionaries it took gone, where its writing stood read of the indexes of the lists
                    V101__works_listed_dated(listedTypes),
                    // The authors and the series dated as their manners were made, where the making stood read of the
                    // indexes of the lists
                    V104__group_manners_dated(listedTypes),
                ),
        ) { db ->
            RenamesBeforeV6.copy(db, preferences.dsl)
        }

    /**
     * The database files of the plugins' own ([PluginDatabase]), by their names: each made by the plugin's schema and
     * migrated by its migrations, as the application's own of a kind ([Schema]) — those written in code given what the
     * dictionaries, migrated before, say ([PluginCodeMigration]).
     */
    private val plugins: Map<String, Database> =
        pluginDatabases.orderedStream().toList().associate { d ->
            require(d.name !in Schema.KINDS) { "A plugin's database named as the application's own: ${d.name}" }
            d.name to
                Database(
                    d.name,
                    DataFolder.database(folder.root, d.name),
                    d.name,
                    code = d.migrations.map { PluginCodeMigration(it, dictionaries.dsl, folder.root) },
                    whenAsked = whenAsked,
                )
        }

    /** Told of a site's files and of a type's as they are opened after the start, as they are first asked of. */
    @Volatile private var siteOpened: (String) -> Unit = {}
    @Volatile private var typeOpened: (String) -> Unit = {}

    /**
     * [site] told of the id of a site whose file is opened from now on — its source's, its corrections' or its grades'
     * — and [type] of a type whose model's is, each as it is first asked of ([Database.opening]).
     */
    fun whenOpened(site: (String) -> Unit, type: (String) -> Unit) {
        siteOpened = site
        typeOpened = type
    }

    /** Whether some file of the site [sourceId] is open: its source's, its corrections' or its grades'. */
    fun siteOpen(sourceId: String): Boolean =
        of(sourceId).let { it.source.isOpen || it.corrections.isOpen || it.ratings.isOpen }

    /** Whether the file of the model of the type [typeId] is open. */
    fun typeOpen(typeId: String): Boolean = type(typeId).model.isOpen

    private val sources: Map<String, SourceDatabases> =
        plugins.sources.associate { s ->
            val dir = folder.source(s.id)
            // Opened before the source's file: its migrations move the texts, the reviews and the pages into it
            val parts = PartStore(dir, whenAsked)
            s.id to
                SourceDatabases(
                    // The pages of a source's file H2 keeps: every pass reads its vectors whole
                    source =
                        Database(
                            "${s.id}/source",
                            dir.resolve("source"),
                            "source",
                            s.migrations,
                            cacheMegabytes = SOURCE_CACHE_MB,
                            code =
                                listOf(
                                    V19__parts_out_of_database(parts),
                                    V26__item_text_size_filled(parts),
                                    V28__item_text_classes_filled(parts),
                                    V53__texts_not_encoded_dropped(parts, TextVectors.blocks(s.id, s.schema).keys),
                                    V58__reviews_out_of_database(lazy { parts.reviews }),
                                    V60__reviews_into_parts(lazy { parts.reviews }, dir),
                                    V61__pages_out_of_database(lazy { parts.pages }),
                                    V65__title_vectors_dropped(parts, TextVectors.blocks(s.id, s.schema).keys),
                                    // The items dated as the index of the list of their type wrote them, where its
                                    // writing stood read of it
                                    V76__items_listed_dated(folder.type(s.contentType).resolve(LIST_INDEX), s.id),
                                    // The names and descriptions of its fandoms dated as the encoding of before stood,
                                    // read of the index of the list of its type
                                    V79__value_encoding_dated(
                                        folder.type(s.contentType).resolve(LIST_INDEX),
                                        s.id,
                                        s.schema.facets
                                            .firstOrNull { it.standard === UniverseFacets.FANDOM_FACET }
                                            ?.key,
                                    ),
                                    // The full-text vectors made by the site's centres, every window with its factor
                                    V86__full_text_vectors_factored(parts, lazy { centres.of(s.id) }, background),
                                    V94__captured_page_keys_filled(s, lazy { parts.pages }, background),
                                ),
                            whenAsked = whenAsked,
                            opening = { siteOpened(s.id) },
                        ),
                    corrections =
                        Database(
                            "${s.id}/corrections",
                            dir.resolve("corrections"),
                            "corrections",
                            placeholders = mapOf("source" to s.id),
                            whenAsked = whenAsked,
                            opening = { siteOpened(s.id) },
                        ),
                    ratings =
                        Database(
                            "${s.id}/ratings",
                            dir.resolve("ratings"),
                            "ratings",
                            whenAsked = whenAsked,
                            opening = { siteOpened(s.id) },
                        ),
                    parts = parts,
                )
        }

    private val types: Map<String, TypeDatabases> =
        plugins.types.associate { t ->
            t.id to
                TypeDatabases(
                    model =
                        Database(
                            "${t.id}/model",
                            folder.type(t.id).resolve("model"),
                            "model",
                            cacheMegabytes = MODEL_CACHE_MB,
                            whenAsked = whenAsked,
                            opening = { typeOpened(t.id) },
                        ),
                    workDuplicates =
                        DuckDatabase(
                            "${t.id}/work_duplicates",
                            folder.type(t.id).resolve("work_duplicates.duckdb"),
                            "duplicate/store.sql",
                            DUPLICATES_MEMORY,
                            whenAsked = whenAsked,
                        ),
                    authorDuplicates =
                        DuckDatabase(
                            "${t.id}/authors_duplicates",
                            folder.type(t.id).resolve("authors_duplicates.duckdb"),
                            "author/store.sql",
                            AUTHOR_DUPLICATES_MEMORY,
                            whenAsked = whenAsked,
                        ),
                    manners = MannerTops(folder.type(t.id), whenAsked),
                )
        }

    fun of(sourceId: String): SourceDatabases = sources[sourceId] ?: error("No such source: $sourceId")

    fun type(typeId: String): TypeDatabases = types[typeId] ?: error("No such content type: $typeId")

    /** The DuckDB files of every content type: the stores of its works' duplicates and of its authors'. */
    fun duckFiles(): List<DuckDatabase> = types.values.flatMap { listOf(it.workDuplicates, it.authorDuplicates) }

    /** The ids of every content type. */
    fun typeIds(): Set<String> = types.keys

    fun model(typeId: String): DSLContext = type(typeId).model.dsl

    override fun dsl(name: String): DSLContext = plugins[name]?.dsl ?: error("No database of a plugin named $name")

    /** Every database file. */
    fun all(): List<Database> =
        sources.values.flatMap { listOf(it.source, it.corrections, it.ratings) } +
            types.values.map { it.model } +
            dictionaries +
            preferences +
            plugins.values

    override fun destroy() {
        // No work begun any more, the one running waited for — closed in the stop of the lifecycle before already
        // ([io.github.vlsergey.recommend4me.task.TasksStop]): never a file closed under a transaction of it
        tasks.close(TasksStop.WAIT)
        sources.values.forEach {
            listOf(it.source, it.corrections, it.ratings).forEach(Database::close)
            it.parts.close()
        }
        types.values.forEach {
            it.model.close()
            it.workDuplicates.close()
            it.authorDuplicates.close()
            it.manners.close()
        }
        dictionaries.close()
        preferences.close()
        plugins.values.forEach(Database::close)
    }

    private companion object {
        /** The file of a content type's index of the list, in its folder: what the migrations read where it stood. */
        const val LIST_INDEX = "list.duckdb"

        /**
         * The pages of a source's file H2 keeps read, in megabytes ([Database.cacheMegabytes]): of fanfics.me the
         * vectors of its texts alone are 416 MB; used only as pages are read.
         */
        const val SOURCE_CACHE_MB = 1024

        /**
         * The pages of a content type's model file H2 keeps read, in megabytes (owner, 2026-11-22: "make the database's
         * cache a gigabyte"): the indexes of 2.6 million candidates of the duplicates, when they were kept there, made
         * in 48 s with it, 85 s with H2's own.
         */
        const val MODEL_CACHE_MB = 1024

        /** The memory the store of the duplicates of a content type takes at most, as DuckDB names it. */
        const val DUPLICATES_MEMORY = "2GB"

        /** The memory the store of the authors' duplicates of a content type takes at most, as DuckDB names it. */
        const val AUTHOR_DUPLICATES_MEMORY = "1GB"
    }
}
