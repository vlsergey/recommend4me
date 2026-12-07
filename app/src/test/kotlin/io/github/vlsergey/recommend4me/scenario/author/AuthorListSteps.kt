package io.github.vlsergey.recommend4me.scenario.author

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.AuthorEntryRequest
import io.github.vlsergey.recommend4me.api.model.AuthorKind
import io.github.vlsergey.recommend4me.api.model.AuthorSide
import io.github.vlsergey.recommend4me.author.AuthorsController
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The authors of a type as their screen lists them — every author with works, the most works first; the merged; those
 * found by a name of theirs — and the entries of the catalogues found for the authors by a name, the user binding an
 * author to one and unbinding it.
 */
class AuthorListSteps(private val stores: Stores, private val authors: AuthorsController) {
    /** The normalized author of an author of a site named "<key> of <site>". */
    private fun authorOf(named: String): Long {
        val source = named.substringAfterLast(" of ")
        val key = named.substringBeforeLast(" of ")
        return stores.typeOf(source).authors.bindingsOf(source, listOf(key))[key] ?: error("$source has no author $key")
    }

    private fun page(type: String, kind: AuthorKind, name: String?, offset: Int, size: Int) =
        authors.listAuthors(type, kind, name, offset, size).body!!.authors

    /** Every author of every page the list shows chosen as [chosen] says: "all", "merged", "named like <name>". */
    private fun listed(type: String, chosen: String): List<AuthorSide> {
        val kind = if (chosen == "merged") AuthorKind.MERGED else AuthorKind.ALL
        val name = chosen.removePrefix("named like ").takeIf { it != chosen }
        val all =
            generateSequence(0) { it + PAGE }
                .map { page(type, kind, name, it, PAGE) }
                .takeWhile { it.isNotEmpty() }
                .flatten()
                .toList()
        assertEquals(all.firstOrNull()?.id, page(type, kind, name, 0, 1).singleOrNull()?.id, "a page of one")
        return all
    }

    /**
     * The authors the list shows chosen as [chosen] says, a row an author — `| author | accounts |`, "<key> of <site>"
     * —, in the order of the rows, of the accounts of the sites the row names.
     */
    @Then("the authors of {string} chosen {string} show:")
    fun show(type: String, chosen: String, rows: DataTable) {
        shown(listed(type, chosen), rows)
    }

    /** The same, the authors of the rows every author listed. */
    @Then("the authors of {string} chosen {string} show only:")
    fun showOnly(type: String, chosen: String, rows: DataTable) {
        val all = listed(type, chosen)
        assertEquals(shown(all, rows), all.map { it.id })
    }

    private fun shown(all: List<AuthorSide>, rows: DataTable): List<Long> {
        val ids = all.map { it.id }
        val wanted = rows.asMaps().map { authorOf(it["author"]!!) }
        val at = wanted.map { ids.indexOf(it) }
        assertTrue(at.all { it >= 0 } && at == at.sorted(), "$wanted in this order among ${ids.size}: $at")
        rows.asMaps().forEachIndexed { k, row ->
            val accounts = row["accounts"] ?: return@forEachIndexed
            val told = all[at[k]].sites.map { "${it.author} of ${it.source}" }.sorted().joinToString(", ")
            assertEquals(accounts, told, "the accounts of ${row["author"]}")
        }
        return wanted
    }

    /**
     * The entries of the catalogues found by the [name] for the authors of the [type], a row an entry — `| entry |
     * authors |`, "<entry> of <catalogue>" and the authors bound to it, "<key> of <site>" by ", ", "none" of none.
     */
    @Then("the entries named {string} found for the authors of {string} show:")
    fun entries(name: String, type: String, rows: DataTable) {
        val found = authors.findAuthorEntries(type, name).body!!
        rows.asMaps().forEach { row ->
            val named = row["entry"]!!
            val entry = found.single {
                it.entry == named.substringBeforeLast(" of ") && it.catalogue == named.substringAfterLast(" of ")
            }
            val bound = row["authors"]!!.split(", ").filter { it != "none" }.map(::authorOf)
            assertEquals(bound, entry.authors.map { it.id }, named)
        }
    }

    @When("the user binds the author {string} of {string} to the entry {string} of {string}")
    fun bound(author: String, source: String, entry: String, catalogue: String) =
        bind("$author of $source", entry, catalogue, true)

    @When("the user unbinds the author {string} of {string} from the entry {string} of {string}")
    fun unbound(author: String, source: String, entry: String, catalogue: String) =
        bind("$author of $source", entry, catalogue, false)

    private fun bind(author: String, entry: String, catalogue: String, bound: Boolean) {
        val request = AuthorEntryRequest(catalogue, entry, bound)
        assertEquals(204, authors.bindAuthorEntry(authorOf(author), request).statusCode.value())
    }

    private companion object {
        /** The authors of a page. */
        const val PAGE = 200
    }
}
