package io.github.vlsergey.recommend4me.database

import io.github.vlsergey.recommend4me.BaseTest
import io.github.vlsergey.recommend4me.plugin.Plugins
import kotlin.test.Test
import kotlin.test.assertEquals
import org.flywaydb.core.Flyway
import org.springframework.beans.factory.annotation.Autowired

/**
 * THE SCHEMA OF A SOURCE'S PLUGIN NAMES THE LAST OF ITS MIGRATIONS ([Database.pluginsMade]): of every location of the
 * migrations of the sources of the tests' application (`db/<name>`), `schema/<name>.sql` is there, and its version is
 * the last migration of the location — a file made by it begins the history of those migrations there, with no Flyway
 * (owner, 2026-12-12: "the migrations in the tests run only to test themselves"). What the script makes is written by
 * hand with every migration: the migrations of a plugin ran on the application's schema of their own time, not of
 * today's, and none of them runs here.
 */
class SourceSchemaTest : BaseTest() {
    @Autowired lateinit var plugins: Plugins

    @Test
    fun `every source's plugin's schema names the last of its migrations`() {
        plugins.sources
            .flatMap { it.migrations }
            .distinct()
            .forEach { location ->
                val name = location.substringAfterLast('/')
                val script =
                    checkNotNull(javaClass.classLoader.getResource("schema/$name.sql")) { "No schema/$name.sql" }
                val last =
                    Flyway.configure(javaClass.classLoader)
                        .dataSource("jdbc:h2:mem:$name", "sa", "")
                        .locations(location)
                        .load()
                        .info()
                        .all()
                        .mapNotNull { it.version }
                        .max()
                assertEquals(last.version, Schema.versionOf(script.readText()), "the version schema/$name.sql names")
            }
    }
}
