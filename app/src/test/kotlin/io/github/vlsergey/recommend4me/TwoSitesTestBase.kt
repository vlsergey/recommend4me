package io.github.vlsergey.recommend4me

import com.sun.net.httpserver.HttpServer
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
import java.net.InetSocketAddress
import java.util.Collections
import javax.imageio.ImageIO
import kotlin.test.assertNotNull
import org.junit.jupiter.api.BeforeAll
import org.springframework.beans.factory.annotation.Autowired

/**
 * THE TWO SITES OF THE TESTS of one content type ([TwoSitesPlugins]), in the one application of the tests ([BaseTest]),
 * and what their classes — [TwoSitesTest], [TwoSitesTagsTest], [TwoSitesSourcesTest] — share: the host of the pictures,
 * the controllers they ask, the pages they capture, a wait for the background. Every test stands alone: it captures the
 * works it reads, of ids of its own.
 */
abstract class TwoSitesTestBase : BaseTest() {

    companion object {
        private val server: HttpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)

        /** How many times the picture host was asked for a picture. */
        val pictureHits: MutableList<String> = Collections.synchronizedList(ArrayList<String>())

        /** The rows of a picture's stripe ([picture]). */
        private val STRIPE = 12..19

        /** The cover the host gives: a picture of its own, which the encoder of the tests reads ([PixelsEncoder]). */
        val PNG = picture(COVER)

        /**
         * A picture of 64×32 of the colour [rgb] with a stripe of its own across it: what the host gives at `/pic-<rgb
         * in hex>.png`, two of one colour alike, of others not.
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

        val pictureBase: String
            get() = "http://127.0.0.1:${server.address.port}"

        private var started = false

        private const val HEX = 16

        /**
         * The host of the pictures started, once in a process: the application of the process reads its pictures from
         * it. The host stops with the tests.
         */
        @JvmStatic
        @BeforeAll
        @Synchronized
        fun start() {
            if (started) return
            server.createContext("/") { exchange ->
                val path = exchange.requestURI.path
                pictureHits += path
                val bytes =
                    when {
                        path == "/cover.png" -> PNG
                        path.startsWith("/pic-") && path.endsWith(".png") ->
                            path.removePrefix("/pic-").removeSuffix(".png").toIntOrNull(HEX)?.let(::picture)
                        else -> null
                    }
                if (bytes != null) {
                    exchange.responseHeaders.add("Content-Type", "image/png")
                    exchange.sendResponseHeaders(200, bytes.size.toLong())
                    exchange.responseBody.use { it.write(bytes) }
                } else {
                    exchange.sendResponseHeaders(404, -1)
                    exchange.close()
                }
            }
            server.start()
            Runtime.getRuntime().addShutdownHook(Thread { server.stop(0) })
            started = true
        }
    }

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
        captures.capturePage(CaptureRequest("https://alpha.example/work/${body.substringBefore('|')}", body))

    protected fun beta(body: String) =
        captures.capturePage(CaptureRequest("https://beta.example/work/${body.substringBefore('|')}", body))

    /** The key of the normalized tag the site's tag [tag] of [source] is bound to. */
    protected fun tagOf(source: String, tag: String) =
        TagRepository.key(stores.type("books")!!.tags.bindingsOf(source, listOf(tag)).getValue(tag))

    /** A value the background makes: the background run, the value [read]. */
    protected fun <T : Any> madeInBackground(read: () -> T?): T {
        background.run()
        return assertNotNull(read())
    }
}
