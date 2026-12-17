package com.samares_engineering.omf.omf_example_plugin.test.suites.testcases.mcp

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/**
 * Minimal MCP Streamable HTTP client for functional tests (JDK HttpClient, no extra dependency).
 * Handles the initialize handshake, the session header and both JSON and SSE-framed responses.
 */
class McpTestClient(private val baseUrl: String, private val token: String? = null) {

    data class ToolResult(val text: String, val isError: Boolean, val imageBase64: String? = null) {
        /** The tool payload parsed as JSON (tools return JSON text unless they failed). */
        val json: JsonObject get() = parser.parseToJsonElement(text).jsonObject
    }

    private val http: HttpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()
    private var nextId = 1
    var sessionId: String? = null
        private set

    fun post(body: String, withSession: Boolean = true, tokenOverride: String? = token): HttpResponse<String> {
        val builder = HttpRequest.newBuilder(URI.create(baseUrl))
            .timeout(Duration.ofSeconds(120))
            .header("Content-Type", "application/json")
            .header("Accept", "application/json, text/event-stream")
            .header("MCP-Protocol-Version", PROTOCOL_VERSION)
        if (withSession) sessionId?.let { builder.header("Mcp-Session-Id", it) }
        tokenOverride?.let { builder.header("Authorization", "Bearer $it") }
        return http.send(builder.POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString())
    }

    /** Sends `initialize` (+ `notifications/initialized` on success) and returns the raw initialize response. */
    fun initialize(): HttpResponse<String> {
        val response = post(
            """{"jsonrpc":"2.0","id":${nextId++},"method":"initialize","params":{"protocolVersion":"$PROTOCOL_VERSION","capabilities":{},"clientInfo":{"name":"omf-functional-test","version":"0"}}}""",
            withSession = false,
        )
        sessionId = response.headers().firstValue("mcp-session-id").orElse(null)
        if (response.statusCode() == 200) post("""{"jsonrpc":"2.0","method":"notifications/initialized"}""")
        return response
    }

    /** JSON-RPC request; returns the `result` object or throws with the JSON-RPC error. */
    fun request(method: String, params: String = "{}"): JsonObject {
        val response = post("""{"jsonrpc":"2.0","id":${nextId++},"method":"$method","params":$params}""")
        check(response.statusCode() == 200) { "HTTP ${response.statusCode()} for $method: ${response.body()}" }
        val message = parser.parseToJsonElement(extractJson(response.body())).jsonObject
        message["error"]?.let { throw IllegalStateException("JSON-RPC error for $method: $it") }
        return message["result"]?.jsonObject ?: throw IllegalStateException("No result for $method: ${response.body()}")
    }

    fun listToolNames(): List<String> =
        request("tools/list").getValue("tools").jsonArray.map { it.jsonObject.getValue("name").jsonPrimitive.content }

    fun callTool(name: String, arguments: String = "{}"): ToolResult {
        val result = request("tools/call", """{"name":"$name","arguments":$arguments}""")
        val content = result.getValue("content").jsonArray.map { it.jsonObject }
        val text = content.first { it["type"]?.jsonPrimitive?.content == "text" }.getValue("text").jsonPrimitive.content
        val image = content.firstOrNull { it["type"]?.jsonPrimitive?.content == "image" }?.getValue("data")?.jsonPrimitive?.content
        val isError = result["isError"]?.jsonPrimitive?.booleanOrNull ?: false
        return ToolResult(text, isError, image)
    }

    /** The server answers with plain JSON, but a Streamable HTTP server may also frame the reply as SSE. */
    private fun extractJson(body: String): String {
        val trimmed = body.trim()
        if (trimmed.startsWith("{")) return trimmed
        return trimmed.lines().filter { it.startsWith("data:") }.lastOrNull()?.removePrefix("data:")?.trim()
            ?: throw IllegalStateException("Unrecognised response body: $body")
    }

    companion object {
        const val PROTOCOL_VERSION = "2025-06-18"
        private val parser = Json { ignoreUnknownKeys = true }
    }
}
