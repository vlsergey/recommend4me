package io.github.vlsergey.recommend4me.plugin

import java.sql.Connection
import org.jooq.DSLContext

/**
 * A DATABASE FILE OF A PLUGIN'S OWN, declared as a Spring bean: `<data>/<name>.mv.db`, opened by the application with
 * its own files, backed up at every start with the user's own data, closed at the stop. A new file is made by the
 * plugin's schema, `schema/<name>.sql` among its resources, its history begun at its last migration; a file there is
 * already, by its migrations, `db/<name>` among its resources — numbered as the application's own —, and by those
 * written in code ([migrations]), of what the application's dictionaries say. The plugin reads and writes it by
 * [PluginDatabases]. Its rows name the application's works, tags, universes and characters by their numbers, no key
 * across the files: the plugin moves them as a foreign key would, by the events the application tells of them.
 */
class PluginDatabase(val name: String, val migrations: List<PluginMigration>)

/**
 * A MIGRATION OF A PLUGIN'S OWN DATABASE WRITTEN IN CODE, numbered among those of `db/<name>` ([version]): what an
 * older file kept made what the plugin keeps now, of what the application's dictionaries — migrated before it — say
 * ([DictionariesBefore]). Its code is in the package of the plugin's migrations, `db.<plugin>`, and nothing else is.
 */
interface PluginMigration {
    /** Its number among the migrations of the file: "3". */
    val version: String

    /** What it does, as the history of the file tells it. */
    val description: String

    /** Done on the plugin's file by its [connection], within the migration's transaction. */
    fun migrate(connection: Connection, dictionaries: DictionariesBefore)
}

/**
 * What a migration of a plugin's database reads of the application's dictionaries, migrated before it, and of the
 * backups of the data the starts took.
 */
interface DictionariesBefore {
    /**
     * The number of the normalized character a value kept before the characters were numbers named (2026-12-10): an
     * entry of a catalogue ("wikidata:Q42"), an original character ("oc:female"), a name the user typed; null of none.
     */
    fun characterOfOldKey(key: String): Long?

    /**
     * What [read] reads of the plugin's database file [name] as the start backed it up right before the dictionaries'
     * migration [version] ran, by a connection that writes nothing: null when that migration did not run on the
     * dictionaries, made after it; refused when it ran and no backup taken before it is found. The characters V88 of
     * the dictionaries merged by what they are based on, the plugin moved by their merges, are moved back so.
     */
    fun <T> backedUpBefore(version: String, name: String, read: (Connection) -> T): T?
}

/** The database files of the plugins ([PluginDatabase]), open, given by the application. */
fun interface PluginDatabases {
    /** The file of the plugin's database [name], open; failing of a name no plugin declared. */
    fun dsl(name: String): DSLContext
}
