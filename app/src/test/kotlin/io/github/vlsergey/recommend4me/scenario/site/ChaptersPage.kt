package io.github.vlsergey.recommend4me.scenario.site

import io.github.vlsergey.recommend4me.source.PartData

/**
 * The page of a work's chapters on a site of the tests ([SiteSource]), at the work's own address and "/chapters" after
 * it: of every chapter a line "§ <id>|<position>|<title>", a blank title of a chapter the page names none, and its text
 * on the lines after it, as it is.
 */
object ChaptersPage {
    private const val HEAD = "§ "

    private val address = Regex("^https://[^/]+\\.example/work/[^/?#]+/chapters$")

    /** The address of the page of the chapters of the work [work] of the site [source]. */
    fun url(source: String, work: String) = "https://$source.example/work/$work/chapters"

    /** Whether the [url] is of a page of a work's chapters. */
    fun isOf(url: String) = address.matches(url)

    /** The page of the [parts] as the site gives it. */
    fun html(parts: List<PartData>): String =
        parts.joinToString("\n") { "$HEAD${it.id}|${it.position}|${it.title.orEmpty()}\n${it.content.orEmpty()}" }

    /** The chapters of the page, each with its text. */
    fun read(html: String): List<PartData> {
        val heads = ArrayList<String>()
        val texts = ArrayList<MutableList<String>>()
        html.lines().forEach { line ->
            if (line.startsWith(HEAD)) {
                heads += line.removePrefix(HEAD)
                texts += ArrayList<String>()
            } else {
                val text = texts.lastOrNull()
                require(text != null || line.isBlank()) { "a text of no chapter: $line" }
                text?.add(line)
            }
        }
        return heads.zip(texts) { head, text ->
            val (id, position, title) = head.split('|', limit = 3)
            PartData(id, position.toInt(), title.ifEmpty { null }, text.joinToString("\n"))
        }
    }
}
