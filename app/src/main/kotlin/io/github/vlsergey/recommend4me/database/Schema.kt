package io.github.vlsergey.recommend4me.database

import java.io.StringReader
import javax.sql.DataSource
import org.h2.util.ScriptReader
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * THE SCHEMA OF A KIND OF DATABASE AS ITS MIGRATIONS LEAVE IT, in one script: `schema/<kind>.sql`. A new file is made
 * by it at once, its history of migrations begun at the last of them — not by every migration since the first, a step
 * after a step (user, 2026-11-18: "an empty database gets the schema of schema.sql alone; an existing one, the
 * migrations"). The script is the one the migrations make, kept so by a test of every kind (`SchemaTest`), which writes
 * it anew when a migration changes it.
 */
object Schema {
    /** Every kind of database of the application: the folders of its migrations, `db/<kind>`. */
    val KINDS = listOf("app", "source", "corrections", "ratings", "model", "dictionaries", "preferences")

    private val VERSION = Regex("""^-- version (\S+)$""", RegexOption.MULTILINE)

    /** The script of the [kind], its placeholders written with their values; null when the kind has none. */
    fun of(kind: String, classLoader: ClassLoader, placeholders: Map<String, String>): String? =
        classLoader.getResource("schema/$kind.sql")?.readText()?.let { script ->
            placeholders.entries.fold(script) { s, (key, value) -> s.replace("\${$key}", value) }
        }

    /** Whether the database has no table of its own yet: a file just made. */
    fun empty(dsl: DSLContext): Boolean =
        !dsl.fetchExists(
            DSL.selectOne().from("INFORMATION_SCHEMA.TABLES").where(DSL.field("TABLE_SCHEMA").eq("PUBLIC"))
        )

    /**
     * The version of the last migration the [script] is made as: its line `-- version <v>`, written by the test of its
     * schema (`SchemaTest`, `PluginDatabaseTest`) or with the migrations of a source's plugin; null of a script of
     * none.
     */
    fun versionOf(script: String): String? = VERSION.find(script)?.groupValues?.get(1)

    /** The line of a script naming the version of the last migration it is made as ([versionOf]). */
    fun versionLine(version: String): String = "-- version $version\n"

    /**
     * The statements beginning the history of the migrations of a file made by a schema at [version], in the [table]
     * Flyway keeps it in, as its baseline writes it: the table and its two rows. A file made so is made with no Flyway
     * (owner, 2026-12-12: "flyway must not run in the tests at all, but for one test of every database's migrations"),
     * and the migrations after [version] are applied to it as to any file.
     */
    fun history(table: String, version: String, description: String): String =
        """
        CREATE CACHED TABLE "PUBLIC"."$table"(
            "installed_rank" INTEGER NOT NULL,
            "version" CHARACTER VARYING(50),
            "description" CHARACTER VARYING(200) NOT NULL,
            "type" CHARACTER VARYING(20) NOT NULL,
            "script" CHARACTER VARYING(1000) NOT NULL,
            "checksum" INTEGER,
            "installed_by" CHARACTER VARYING(100) NOT NULL,
            "installed_on" TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
            "execution_time" INTEGER NOT NULL,
            "success" BOOLEAN NOT NULL
        );
        ALTER TABLE "PUBLIC"."$table" ADD CONSTRAINT "PUBLIC"."${table}_pk" PRIMARY KEY("installed_rank");
        CREATE INDEX "PUBLIC"."${table}_s_idx" ON "PUBLIC"."$table"("success" NULLS FIRST);
        INSERT INTO "PUBLIC"."$table"("installed_rank", "version", "description", "type", "script", "checksum",
            "installed_by", "execution_time", "success") VALUES
        (-1, NULL, '<< Flyway Schema History table created >>', 'TABLE', '', NULL, 'SA', 0, TRUE),
        (1, '$version', '$description', 'BASELINE', '$description', NULL, 'SA', 0, TRUE);
        """
            .trimIndent()

    /** Runs the [script], a statement after a statement, in one transaction. */
    fun run(pool: DataSource, script: String) {
        pool.connection.use { c ->
            c.autoCommit = false
            c.createStatement().use { s ->
                val reader = ScriptReader(StringReader(script))
                generateSequence { reader.readStatement() }.filter { it.isNotBlank() }.forEach { s.execute(it) }
            }
            c.commit()
        }
    }
}
