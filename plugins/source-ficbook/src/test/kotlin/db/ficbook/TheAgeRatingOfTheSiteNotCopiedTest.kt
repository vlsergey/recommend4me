package db.ficbook

import java.sql.Connection
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import org.flywaydb.core.api.configuration.Configuration
import org.flywaydb.core.api.migration.Context

/** The copy of the age rating the site states goes from every work, a portion at a time; the site's own stays. */
class TheAgeRatingOfTheSiteNotCopiedTest {

    private fun Connection.run(sql: String) = prepareStatement(sql).use { it.executeUpdate() }

    @Test
    fun `the copied age rating of every work goes, the site's stays`() {
        DriverManager.getConnection("jdbc:h2:mem:age-rating-not-copied;DB_CLOSE_DELAY=-1").use { c ->
            c.run("CREATE TABLE item (internal_id BIGINT PRIMARY KEY)")
            c.run("CREATE TABLE item_facet (item_id BIGINT, facet VARCHAR, value_key VARCHAR, position INT)")
            // Works of two portions
            c.run("INSERT INTO item VALUES (1), (60000)")
            c.run(
                "INSERT INTO item_facet VALUES (1, 'age-rating', 'r', 0), (1, 'tag', '12', 0), " +
                    "(60000, 'age-rating', 'g', 0)"
            )
            V9__the_age_rating_of_the_site_not_copied()
                .migrate(
                    object : Context {
                        override fun getConfiguration(): Configuration = error("not read")

                        override fun getConnection() = c
                    }
                )
            c.prepareStatement("SELECT item_id, facet FROM item_facet ORDER BY item_id").use { s ->
                s.executeQuery().use { r ->
                    val left = buildList { while (r.next()) add(r.getLong(1) to r.getString(2)) }
                    assertEquals(listOf(1L to "tag"), left)
                }
            }
        }
    }
}
