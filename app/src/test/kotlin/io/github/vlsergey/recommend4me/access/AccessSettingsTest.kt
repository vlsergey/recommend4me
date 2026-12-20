package io.github.vlsergey.recommend4me.access

import io.github.vlsergey.recommend4me.linkage.StartupWeb
import jakarta.servlet.http.HttpServlet
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import java.net.InetAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.springframework.boot.env.YamlPropertySourceLoader
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory
import org.springframework.core.env.StandardEnvironment
import org.springframework.core.io.ByteArrayResource
import org.springframework.mock.web.MockFilterChain
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.web.client.RestClient
import tools.jackson.databind.json.JsonMapper

class AccessSettingsTest {

    private fun environment(yaml: String) =
        StandardEnvironment().apply {
            YamlPropertySourceLoader().load("personal", ByteArrayResource(yaml.toByteArray())).forEach {
                propertySources.addFirst(it)
            }
        }

    @Test
    fun `the lists of the personal configuration are read as YAML writes them`() {
        val settings =
            AccessSettings(
                environment(
                    """
                    recommend4me:
                      access:
                        networks: [100.64.0.0/10, "fd7a:115c:a1b2::/48"]
                        hosts: [.ts.net]
                    """
                        .trimIndent()
                )
            )
        assertEquals(listOf("100.64.0.0/10", "fd7a:115c:a1b2::/48"), settings.networks)
        assertEquals(listOf(".ts.net"), settings.hosts)
        assertTrue(Guard(settings).ours("my-pc.tail1234.ts.net"))
    }

    @Test
    fun `a request refused is answered as a problem by the key of its words`() {
        val guard = Guard(AccessSettings(environment("recommend4me:\n  access:\n    networks: []\n")))
        val request = MockHttpServletRequest("GET", "/api/types").apply { remoteAddr = "8.8.8.8" }
        val response = MockHttpServletResponse()
        guard.doFilter(request, response, MockFilterChain())
        assertEquals(403, response.status)
        assertEquals("application/problem+json", response.contentType?.substringBefore(';'))
        val problem = JsonMapper.builder().build().readTree(response.contentAsString)
        assertEquals("standard:error.accessRefused", problem.get("code").asString())
        assertEquals(403, problem.get("status").asInt())
        assertTrue(problem.get("params").isEmpty)
    }

    @Test
    fun `without a personal configuration the application is open to nothing beyond itself`() {
        val settings = AccessSettings(environment("recommend4me:\n  access:\n    networks: []\n"))
        assertTrue(settings.networks.isEmpty() && settings.hosts.isEmpty())
    }

    @Test
    fun `Tomcat leaves the port to the startup page until its connectors start`() {
        val settings = AccessSettings(environment("recommend4me:\n  access:\n    networks: []\n"))
        StartupWeb(Addresses(emptyList())::allowed, Guard(settings)::ours).use { startup ->
            val port = startup.listen(InetAddress.getByName("127.0.0.1"), 0)
            val factory = TomcatServletWebServerFactory(port)
            Listeners(settings, virtualThreads = true).customize(factory)
            val servlet =
                object : HttpServlet() {
                    override fun doGet(request: HttpServletRequest, response: HttpServletResponse) {
                        response.status = HttpServletResponse.SC_NO_CONTENT
                    }
                }
            val server = factory.getWebServer({ context -> context.addServlet("books", servlet).addMapping("/books") })
            val client = RestClient.create("http://127.0.0.1:$port")
            try {
                val pending = client.get().uri("/books").retrieve().toBodilessEntity()
                assertEquals("1", pending.headers.getFirst("X-Recommend4me-Startup"))
                startup.close()
                server.start()
                val ready = client.get().uri("/books").retrieve().toBodilessEntity()
                assertEquals(HttpServletResponse.SC_NO_CONTENT, ready.statusCode.value())
            } finally {
                server.stop()
                server.destroy()
            }
        }
    }
}
