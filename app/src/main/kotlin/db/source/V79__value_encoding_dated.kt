package db.source

import db.worklist.ListPlacesRead
import java.nio.file.Path
import java.sql.Connection
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger(V79__value_encoding_dated::class.java)

/**
 * THE NAMES AND THE DESCRIPTIONS OF THE SITE'S FANDOMS DATED AS THEY WERE ENCODED (owner, 2026-12-15: "there must be no
 * tasks of several anchors; make it dates by the model of the data too"): a value's name and its description keep when
 * they were encoded (V78), and wait since their change after it (V80). Of before, the index of the list of the site's
 * type kept where the encoding of the [source]'s fandoms ([facet], none of a site with no fandoms) stood among the
 * changes of their names and of their descriptions apart, by the date and the key, those of no date first ([list], read
 * by [ListPlacesRead]; "encoder|date or -|key"): the rows up to there are dated encoded as of their change, those after
 * it wait. The rows of one facet, one statement each.
 */
@Suppress("ClassName")
class V79__value_encoding_dated(private val list: Path, private val source: String, private val facet: String?) :
    BaseJavaMigration() {

    override fun migrate(context: Context) {
        val facet = facet ?: return
        val places = ListPlacesRead.of(list, "fandomVectors:$source:")
        val names = places["fandomVectors:$source:names"]?.let { dated(context.connection, NAMES, facet, it) }
        val said = places["fandomVectors:$source:descriptions"]?.let { dated(context.connection, SAID, facet, it) }
        log.info(
            "{}: {} names and {} descriptions of fandoms dated encoded as the encoding stood, the rest wait",
            source,
            names ?: 0,
            said ?: 0,
        )
    }

    /** The rows of the [table] of the [facet] up to the place [kept], dated encoded: how many. */
    private fun dated(c: Connection, table: Table, facet: String, kept: String): Int {
        val (_, at, key) = kept.split('|', limit = PARTS).takeIf { it.size == PARTS } ?: return 0
        val upTo =
            if (at == "-") "changed_at IS NULL AND value_key <= ?"
            else
                "(changed_at IS NULL OR changed_at < TIMESTAMP WITH TIME ZONE '$at' OR " +
                    "(changed_at = TIMESTAMP WITH TIME ZONE '$at' AND value_key <= ?))"
        return c.prepareStatement(
                "UPDATE ${table.name} SET ${table.encoded} = COALESCE(changed_at, TIMESTAMP WITH TIME ZONE " +
                    "'1970-01-01 00:00:00+00') WHERE facet = ? AND $upTo"
            )
            .use {
                it.setString(1, facet)
                it.setString(2, key)
                it.executeUpdate()
            }
    }

    /** A table of texts of the values and its column of when they were encoded. */
    private class Table(val name: String, val encoded: String)

    private companion object {
        val NAMES = Table("facet_value", "name_encoded_at")
        val SAID = Table("facet_value_description", "encoded_at")

        /** The encoder, the date and the key. */
        const val PARTS = 3
    }
}
