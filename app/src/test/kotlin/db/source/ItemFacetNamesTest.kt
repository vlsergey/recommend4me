package db.source

import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import org.flywaydb.core.api.configuration.Configuration
import org.flywaydb.core.api.migration.Context

/**
 * A source's file of the time a work kept its values' keys alone, migrated: every value given the name the source has
 * of its key now, one named already keeping its name ([V22__item_facet_names]).
 */
class ItemFacetNamesTest {

    /** The works written before the names were kept are given the names the source has of their keys now. */
    @Test
    fun `the values written before are given the names of their keys`() {
        DriverManager.getConnection("jdbc:h2:mem:item-facet-names;DB_CLOSE_DELAY=-1").use { c ->
            fun run(sql: String) = c.createStatement().use { it.executeUpdate(sql) }
            run(
                "CREATE TABLE item_facet (item_id VARCHAR, facet VARCHAR, value_key VARCHAR, position INT, " +
                    "name VARCHAR, PRIMARY KEY (item_id, facet, value_key))"
            )
            run("CREATE TABLE facet_value (facet VARCHAR, value_key VARCHAR, name VARCHAR)")
            run("INSERT INTO facet_value VALUES ('tag', 't1', 'One'), ('author', 't1', 'Ann')")
            run("INSERT INTO item_facet VALUES ('w1', 'tag', 't1', 0, NULL), ('w1', 'author', 't1', 0, NULL)")
            run("INSERT INTO item_facet VALUES ('w2', 'tag', 't1', 0, 'Uno'), ('w2', 'tag', 'none', 1, NULL)")
            V22__item_facet_names()
                .migrate(
                    object : Context {
                        override fun getConfiguration(): Configuration = error("not read")

                        override fun getConnection() = c
                    }
                )
            val rows =
                c.createStatement().use { s ->
                    s.executeQuery("SELECT item_id, facet, value_key, name FROM item_facet ORDER BY 1, 2, 3").use { r ->
                        buildList { while (r.next()) add((1..4).map { r.getString(it) }) }
                    }
                }
            assertEquals(
                listOf(
                    listOf("w1", "author", "t1", "Ann"),
                    listOf("w1", "tag", "t1", "One"),
                    listOf("w2", "tag", "none", null),
                    listOf("w2", "tag", "t1", "Uno"),
                ),
                rows,
            )
        }
    }
}
