package io.github.vlsergey.recommend4me.scenario.agent

import kotlin.test.assertEquals
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.core.type.TypeReference
import tools.jackson.databind.json.JsonMapper

/**
 * The API of the plugin of the AI notes (`/api/plugins/ai-notes/…`) asked over HTTP, as the agents and the web
 * interface ask it: the JSON they send read as the application reads it, the answer as they read it.
 */
class AgentsAsk(private val json: JsonMapper, context: WebApplicationContext) {
    private val http: MockMvc = MockMvcBuilders.webAppContextSetup(context).build()

    /** The answer of [method] of [path] — of [params], sending [body] — read as [type]; anything but 200 fails. */
    fun <T> answer(
        method: HttpMethod,
        path: String,
        type: TypeReference<T>,
        body: Any? = null,
        params: Map<String, String> = emptyMap(),
    ): T {
        val answer = http.perform(asked(method, path, body, params)).andReturn().response
        assertEquals(200, answer.status, answer.contentAsString)
        return json.readValue(answer.contentAsString, type)
    }

    /** [method] of [path] refused as of what it names not being there: 404 with the application's words of it. */
    fun assertNotFound(method: HttpMethod, path: String, body: Any? = null) {
        val answer = http.perform(asked(method, path, body, emptyMap())).andReturn().response
        assertEquals(404, answer.status, answer.contentAsString)
        assertEquals(NOT_FOUND, json.readTree(answer.contentAsString).get("code").asString())
    }

    /** [method] of [path] sending [body] refused as a conflict: 409 of the refusal [code], the application's words. */
    fun assertRefused(method: HttpMethod, path: String, body: Any, code: String) =
        assertRefusedAs(method, path, body, CONFLICT, code)

    /** [method] of [path] sending [body] refused with the [status] of the refusal [code], the application's words. */
    fun assertRefusedAs(method: HttpMethod, path: String, body: Any, status: Int, code: String) {
        val answer = http.perform(asked(method, path, body, emptyMap())).andReturn().response
        assertEquals(status, answer.status, answer.contentAsString)
        assertEquals("standard:error.$code", json.readTree(answer.contentAsString).get("code").asString())
    }

    private fun asked(
        method: HttpMethod,
        path: String,
        body: Any?,
        params: Map<String, String>,
    ): MockHttpServletRequestBuilder {
        val asked = request(method, "$ROOT$path")
        params.forEach { (name, value) -> asked.param(name, value) }
        body?.let { asked.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(it)) }
        return asked
    }

    private companion object {
        const val ROOT = "/api/plugins/ai-notes"
        const val NOT_FOUND = "standard:error.notFound"
        const val CONFLICT = 409
    }
}
