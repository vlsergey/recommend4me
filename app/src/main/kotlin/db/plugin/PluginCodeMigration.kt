package db.plugin

import io.github.vlsergey.recommend4me.plugin.PluginMigration
import java.nio.file.Path
import org.flywaydb.core.api.MigrationVersion
import org.flywaydb.core.api.migration.Context
import org.flywaydb.core.api.migration.JavaMigration
import org.jooq.DSLContext

/**
 * A MIGRATION OF A PLUGIN'S OWN DATABASE WRITTEN IN CODE ([PluginMigration]) as the migrations of its file run it:
 * numbered among them, done within its transaction, given what the application's dictionaries — migrated before it,
 * read by [dictionaries] — say and the backups of the data folder [data] keep ([DictionariesRead]). Named by the
 * plugin's migration, not by its own class, as Flyway's base class of the migrations in code would name it.
 */
class PluginCodeMigration(
    private val migration: PluginMigration,
    private val dictionaries: DSLContext,
    private val data: Path,
) : JavaMigration {
    override fun getVersion(): MigrationVersion = MigrationVersion.fromVersion(migration.version)

    override fun getDescription(): String = migration.description

    /** None: a migration in code is told by its version alone. */
    override fun getChecksum(): Int? = null

    override fun canExecuteInTransaction() = true

    override fun migrate(context: Context) = dictionaries.connection { c ->
        migration.migrate(context.connection, DictionariesRead(c, data))
    }
}
