package io.github.vlsergey.recommend4me

import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.author.AuthorsController
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.capture.Captures
import io.github.vlsergey.recommend4me.correction.CorrectionsController
import io.github.vlsergey.recommend4me.duplicate.DuplicatesController
import io.github.vlsergey.recommend4me.item.ExplanationController
import io.github.vlsergey.recommend4me.item.FiltersController
import io.github.vlsergey.recommend4me.item.GradesController
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.MarksController
import io.github.vlsergey.recommend4me.item.SearchController
import io.github.vlsergey.recommend4me.job.Jobs
import io.github.vlsergey.recommend4me.job.JobsController
import io.github.vlsergey.recommend4me.model.ModelController
import io.github.vlsergey.recommend4me.settings.Settings
import io.github.vlsergey.recommend4me.settings.SettingsController
import io.github.vlsergey.recommend4me.size.WordsPerCharLearning
import io.github.vlsergey.recommend4me.size.WorkSizes
import io.github.vlsergey.recommend4me.source.SourceContexts
import io.github.vlsergey.recommend4me.tag.TagRenaming
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.tag.Tags
import io.github.vlsergey.recommend4me.tag.TagsController
import io.github.vlsergey.recommend4me.worklist.ListIndexes
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.assertNotNull
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType

/**
 * THE TWO SITES OF THE TESTS of one content type ([TwoSitesPlugins]), in the one application of the tests ([BaseTest]),
 * and what their classes — [TwoSitesTest], [TwoSitesTagsTest], [TwoSitesSourcesTest] — share: the host of the pictures,
 * one of the sites of the tests ([FakeSites]) giving the picture a captured page names, the controllers they ask, the
 * pages they capture, a wait for the background. Every test stands alone: it captures the works it reads, of ids of its
 * own.
 */
abstract class TwoSitesTestBase : BaseTest() {

    companion object {
        /** The rows of a picture's stripe ([picture]). */
        private val STRIPE = 12..19

        /** The cover the host gives: a picture of its own, which the encoder of the tests reads ([PixelsEncoder]). */
        val PNG = picture(COVER)

        /**
         * A picture of 64×32 of the colour [rgb] with a stripe of its own across it: what the host gives at `/pic-<rgb
         * in hex>.png` ([pictureOf]), two of one colour alike, of others not.
         */
        fun picture(rgb: Int): ByteArray {
            val image = BufferedImage(PICTURE_WIDTH, PICTURE_HEIGHT, BufferedImage.TYPE_INT_RGB)
            for (y in 0 until PICTURE_HEIGHT) for (x in 0 until PICTURE_WIDTH) image.setRGB(
                x,
                y,
                if (y in STRIPE) rgb xor STRIPE_MASK else rgb,
            )
            return ByteArrayOutputStream().also { ImageIO.write(image, "png", it) }.toByteArray()
        }

        /** The address of a picture of the colour [rgb] the host gives ([picture]). */
        fun pictureOf(rgb: Int) = "pic-%06x.png".format(rgb)

        private const val COVER = 0x3060C0
        private const val PICTURE_WIDTH = 64
        private const val PICTURE_HEIGHT = 32
        private const val STRIPE_MASK = 0x202020

        /** The host of the pictures. */
        const val pictureBase = "https://pictures.example"

        private const val HEX = 16

        /** The field of a captured page naming the work's picture. */
        private const val PICTURE = 4

        /** The picture the host gives at [name] — the cover, one of a colour ([pictureOf]) —; null of any other. */
        private fun pictureAt(name: String): ByteArray? =
            when {
                name == "cover.png" -> PNG
                name.startsWith("pic-") && name.endsWith(".png") ->
                    name.removePrefix("pic-").removeSuffix(".png").toIntOrNull(HEX)?.let(::picture)
                else -> null
            }
    }

    /** The sites of the tests: the host of the pictures one of them. */
    @Autowired lateinit var sites: FakeSites

    @Autowired lateinit var captures: CaptureController
    @Autowired lateinit var captured: Captures
    @Autowired lateinit var items: ItemsController
    @Autowired lateinit var searchController: SearchController
    @Autowired lateinit var filtersController: FiltersController
    @Autowired lateinit var explanationController: ExplanationController
    @Autowired lateinit var gradesController: GradesController
    @Autowired lateinit var marksController: MarksController
    @Autowired lateinit var corrections: CorrectionsController
    @Autowired lateinit var duplicates: DuplicatesController
    @Autowired lateinit var authors: AuthorsController
    @Autowired lateinit var tags: TagsController
    @Autowired lateinit var listIndexes: ListIndexes
    @Autowired lateinit var jobs: Jobs
    @Autowired lateinit var jobsApi: JobsController
    @Autowired lateinit var settingsApi: SettingsController
    @Autowired lateinit var settings: Settings
    @Autowired lateinit var model: ModelController
    @Autowired lateinit var tagService: Tags
    @Autowired lateinit var tagRenaming: TagRenaming
    @Autowired lateinit var contexts: SourceContexts
    @Autowired lateinit var searchDocuments: io.github.vlsergey.recommend4me.search.SearchDocuments
    @Autowired lateinit var workSizes: WorkSizes

    @Autowired lateinit var sizeLearning: WordsPerCharLearning

    protected fun alpha(body: String) =
        captures.capturePage(CaptureRequest("https://alpha.example/work/${body.substringBefore('|')}", hosted(body)))

    protected fun beta(body: String) =
        captures.capturePage(CaptureRequest("https://beta.example/work/${body.substringBefore('|')}", hosted(body)))

    /** The page [body] of a work, the picture it names given by the host when it has one ([pictureAt]). */
    private fun hosted(body: String): String {
        val name = body.split('|').getOrNull(PICTURE).orEmpty()
        pictureAt(name)?.let { sites.answers("$pictureBase/$name", it, MediaType.IMAGE_PNG) }
        return body
    }

    /** The pictures of the host asked for since the request numbered [since] of the sites, by their paths. */
    protected fun pictureHits(since: Int): List<String> =
        sites.asked.drop(since).filter { it.startsWith(pictureBase) }.map { it.removePrefix(pictureBase) }

    /** The key of the normalized tag the site's tag [tag] of [source] is bound to. */
    protected fun tagOf(source: String, tag: String) =
        TagRepository.key(stores.type("books")!!.tags.bindingsOf(source, listOf(tag)).getValue(tag))

    /** A value the background makes: the background run, the value [read]. */
    protected fun <T : Any> madeInBackground(read: () -> T?): T {
        background.run()
        return assertNotNull(read())
    }
}
