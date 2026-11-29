package io.github.vlsergey.recommend4me

import io.github.vlsergey.recommend4me.api.model.AuthorMergedBy
import io.github.vlsergey.recommend4me.contenttype.Books
import io.github.vlsergey.recommend4me.source.FacetValue
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import org.junit.jupiter.api.Test

/**
 * An author a site gave by the name alone — a dump, under the prefix the source says of such keys — is one with the
 * author of that name the site's page gives a key of: merged into its normalized author as soon as the page comes,
 * whatever other works the name still has, marked as merged by the name; a name no key has stays.
 */
class NamedAuthorsTest : TwoSitesTestBase() {

    @Test
    fun `the key of a name merged into the key of the same name a page gives`() {
        alpha("na1|Lorem|hay|Lorem ipsum dolor||")
        alpha("na2|Ipsum|hay|Sit amet consectetur||")
        alpha("na3|Dolor|hay|Adipiscing elit||")
        val alpha = stores.source("alpha")!!
        // A dump gave the works their authors by the names alone: Nell of two works, Ned of one
        alpha.items.setFacet(idOf("alpha", "na1"), Books.AUTHOR.key, listOf(FacetValue("name:Nell", "Nell")))
        alpha.items.setFacet(idOf("alpha", "na2"), Books.AUTHOR.key, listOf(FacetValue("name:Nell", "Nell")))
        alpha.items.setFacet(idOf("alpha", "na3"), Books.AUTHOR.key, listOf(FacetValue("name:Ned", "Ned")))
        val dictionary = stores.type("books")!!.authors
        val byName = dictionary.bindingsOf("alpha", listOf("name:Nell")).getValue("name:Nell")

        // The site's page gives the first work her own key; the dump's author of the name is she
        alpha.items.setFacet(idOf("alpha", "na1"), Books.AUTHOR.key, listOf(FacetValue("na-nell", "Nell")))
        val nell = dictionary.bindingsOf("alpha", listOf("na-nell")).getValue("na-nell")
        assertNotEquals(byName, nell)
        assertEquals(nell, dictionary.bindingsOf("alpha", listOf("name:Nell"))["name:Nell"])
        val merged = authors.getAuthor("books", nell).body!!.sites.single { it.author == "name:Nell" }.mergedBy!!
        assertEquals(AuthorMergedBy.By.NAME, merged.by)

        // Ned's name has no key of the site: his stays as it was
        assertNotEquals(nell, dictionary.bindingsOf("alpha", listOf("name:Ned"))["name:Ned"])
    }

    /** A beta of a work is a person of the site: the author the dump gave by her name is she, no author of the work. */
    @Test
    fun `the key of a name merged into the key of a beta of the same name, no author of the work`() {
        alpha("nb1|Lorem|hay|Lorem ipsum dolor||")
        alpha("nb2|Ipsum|hay|Sit amet consectetur||")
        val alpha = stores.source("alpha")!!
        alpha.items.setFacet(idOf("alpha", "nb1"), Books.AUTHOR.key, listOf(FacetValue("name:Bea", "Bea")))
        alpha.items.setFacet(idOf("alpha", "nb2"), Books.AUTHOR.key, listOf(FacetValue("name:Bea", "Bea")))
        val dictionary = stores.type("books")!!.authors

        // The site's page of the first work: its author another, Bea its beta
        alpha.items.setFacet(idOf("alpha", "nb1"), Books.AUTHOR.key, listOf(FacetValue("nb-amy", "Amy")))
        alpha.items.setFacet(idOf("alpha", "nb1"), "beta", listOf(FacetValue("nb-bea", "Bea")))
        val bea = dictionary.bindingsOf("alpha", listOf("nb-bea")).getValue("nb-bea")
        assertEquals(bea, dictionary.bindingsOf("alpha", listOf("name:Bea"))["name:Bea"])
        assertEquals(
            listOf("nb-amy"),
            alpha.items.facetsOf(listOf(idOf("alpha", "nb1"))).getValue(idOf("alpha", "nb1"))[Books.AUTHOR.key],
        )
    }
}
