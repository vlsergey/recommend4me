package db.ficbook

import java.sql.Connection
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import org.flywaydb.core.api.configuration.Configuration
import org.flywaydb.core.api.migration.Context

/**
 * A work's direction, age rating and status move from the rows of the values to the columns of its row, the first the
 * site listed of a work that had more; the rows go, the other facets' stay.
 */
class FacetsOfOneValueInTheItemRowTest {

    private fun Connection.run(sql: String) = prepareStatement(sql).use { it.executeUpdate() }

    private fun Connection.rows(sql: String): List<List<String?>> =
        prepareStatement(sql).use { s ->
            s.executeQuery().use { r ->
                buildList { while (r.next()) add((1..r.metaData.columnCount).map { r.getString(it) }) }
            }
        }

    @Test
    fun `a work's values of the facets of one value move to its row, a portion of the works at a time`() {
        DriverManager.getConnection("jdbc:h2:mem:facets-of-one-value;DB_CLOSE_DELAY=-1").use { c ->
            c.run("CREATE TABLE item (internal_id BIGINT PRIMARY KEY)")
            c.run(
                "CREATE TABLE item_facet (item_id BIGINT, facet VARCHAR, value_key VARCHAR, position INT, " +
                    "name VARCHAR, PRIMARY KEY (item_id, facet, value_key))"
            )
            // Works of two portions, one of no values of them
            c.run("INSERT INTO item VALUES (1), (2), (3), (15000)")
            c.run(
                "INSERT INTO item_facet VALUES (1, 'direction', 'het', 0, 'Гет'), " +
                    "(1, 'status', 'finished', 0, NULL), (1, 'age-rating-site', 'r', 0, NULL), " +
                    "(1, 'tag', '12', 0, 'AU'), " +
                    "(2, 'age-rating-site', 'pg-13', 1, NULL), (2, 'age-rating-site', 'g', 0, NULL), " +
                    "(15000, 'status', 'frozen', 0, NULL)"
            )
            V8__facets_of_one_value_in_the_item_row()
                .migrate(
                    object : Context {
                        override fun getConfiguration(): Configuration = error("not read")

                        override fun getConnection() = c
                    }
                )
            assertEquals(
                listOf(
                    listOf("1", "het", "r", "finished"),
                    listOf("2", null, "g", null),
                    listOf("3", null, null, null),
                    listOf("15000", null, null, "frozen"),
                ),
                c.rows(
                    "SELECT internal_id, facet_direction, facet_age_rating_site, facet_status FROM item " +
                        "ORDER BY internal_id"
                ),
            )
            assertEquals(listOf(listOf("1", "tag", "12")), c.rows("SELECT item_id, facet, value_key FROM item_facet"))
        }
    }
}
