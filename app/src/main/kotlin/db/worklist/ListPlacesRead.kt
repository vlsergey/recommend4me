package db.worklist

import java.nio.file.Files
import java.nio.file.Path
import java.sql.DriverManager
import java.util.Properties

/**
 * WHERE THE WRITING OF AN INDEX OF THE LIST OF BEFORE STOOD, read by the migrations bringing it to the dates of the
 * rows written ([db.source.V76__items_listed_dated], [db.dictionaries.V101__works_listed_dated]): of the file of an
 * index, the marks it kept of where its writing stood, read alone, the file closed before the application opens it. Of
 * no file, none. The marks themselves go as the application opens the file ([ListPlacesGone]).
 */
object ListPlacesRead {

    /** Of the index of the list [file], its marks whose names begin with [prefix], by their names. */
    fun of(file: Path, prefix: String): Map<String, String> {
        if (!Files.exists(file)) return emptyMap()
        val readOnly = Properties().apply { setProperty("duckdb.read_only", "true") }
        return DriverManager.getConnection("jdbc:duckdb:${file.toAbsolutePath()}", readOnly).use { c ->
            c.prepareStatement("SELECT name, content FROM list_mark WHERE starts_with(name, ?)").use { s ->
                s.setString(1, prefix)
                s.executeQuery().use { rs -> buildMap { while (rs.next()) put(rs.getString(1), rs.getString(2)) } }
            }
        }
    }

    /**
     * A place among the changes kept as `<date>|<number>` — after the row [number] changed at the date, none of a row
     * of no date —: the date, the number.
     */
    fun place(kept: String): Pair<String?, Long> {
        val (at, number) = kept.split('|', limit = 2)
        return at.takeIf { it.isNotEmpty() } to number.toLong()
    }
}
