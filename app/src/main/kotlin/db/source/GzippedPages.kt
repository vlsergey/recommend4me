package db.source

import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * The HTML of a page as the database kept it till V61 moved it out: gzipped, a page at a time. Copied of what the
 * application did then, for the migrations that read and write it so (V10, V61).
 */
internal object GzippedPages {
    fun gzip(text: String): ByteArray {
        val bytes = ByteArrayOutputStream()
        GZIPOutputStream(bytes).use { it.write(text.toByteArray(Charsets.UTF_8)) }
        return bytes.toByteArray()
    }

    fun gunzip(bytes: ByteArray): String =
        GZIPInputStream(bytes.inputStream()).use { String(it.readBytes(), Charsets.UTF_8) }
}
