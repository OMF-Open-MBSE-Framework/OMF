/*******************************************************************************
 * @copyright Copyright (c) 2022-2026 Samares-Engineering
 * @Licence: EPL 2.0
 ******************************************************************************/

package com.samares_engineering.omf.omf_public_features.mcp_reflective

import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Element
import com.samares_engineering.omf.omf_core_framework.errormanagement2.logging.SysoutColorPrinter
import com.samares_engineering.omf.omf_core_framework.utils.OMFUtils
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.awt.Color
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import javax.swing.SwingUtilities

/**
 * HTTP facade for [MCPFeature].
 *
 * REST (legacy / tests):
 * - GET  /mcp
 * - GET  /mcp/{category}
 * - POST /mcp/{category}/{name}   body: {"args":[...]} or [...]
 *
 * MCP Streamable HTTP (JSON-RPC 2.0 on POST /mcp):
 * - initialize, notifications/initialized, tools/list, tools/call, ping
 *
 * An argument `{"elementId":"..."}` is resolved to the project element with that id, including inside lists.
 */
object MCPHttpServer {

    const val DEFAULT_PORT = 9851
    const val SERVER_NAME = "omf-mcp"
    const val PROTOCOL_VERSION_DEFAULT = "2024-11-05"
    const val PROTOCOL_VERSION_ALT = "2025-03-26"

    private val categories = listOf(
        MCPFeature.CATEGORY_FACTORY,
        MCPFeature.CATEGORY_LAYOUT,
        MCPFeature.CATEGORY_ACTION,
        MCPFeature.CATEGORY_UNDO,
        MCPFeature.CATEGORY_REDO,
        MCPFeature.CATEGORY_SIMULATION,
        MCPFeature.CATEGORY_COLOR,
        MCPFeature.CATEGORY_PROJECT,
        MCPFeature.CATEGORY_MODEL,
        MCPFeature.CATEGORY_CREATE,
        MCPFeature.CATEGORY_DIAGRAM,
        MCPFeature.CATEGORY_BROWSER
    )

    private const val TOOL_LIST = "omf_list"

    private var server: HttpServer? = null
    private var owner: MCPFeature? = null
    private var httpExecutor: ExecutorService? = null

    @JvmStatic
    fun start(feature: MCPFeature, port: Int = DEFAULT_PORT) {
        synchronized(this) {
            if (server != null) {
                SysoutColorPrinter.status("[MCP] HTTP server already listening, skip bind on $port")
                return
            }
            val http = HttpServer.create(InetSocketAddress("127.0.0.1", port), 0)
            http.createContext("/mcp") { exchange -> handle(feature, exchange) }
            val pool = Executors.newCachedThreadPool { runnable ->
                Thread(runnable, "omf-mcp-http").apply { isDaemon = true }
            }
            http.executor = pool
            httpExecutor = pool
            http.start()
            server = http
            owner = feature
            SysoutColorPrinter.status("[MCP] HTTP server on http://127.0.0.1:$port/mcp")
        }
    }

    @JvmStatic
    fun stop(feature: MCPFeature) {
        synchronized(this) {
            if (owner !== feature) return
            server?.stop(0)
            httpExecutor?.shutdownNow()
            httpExecutor = null
            server = null
            owner = null
            SysoutColorPrinter.status("[MCP] HTTP server stopped")
        }
    }

    /**
     * One `POST /mcp/{category}/{name}` call, without the HTTP: the reply body as a map,
     * `{ok:true, result}` or `{ok:false, error}`. Used by the relay bridge, which has its own allow-list.
     */
    @JvmStatic
    fun callTool(category: String, name: String, rawArgs: List<Any?>): Map<String, Any?> {
        val feature = synchronized(this) { owner }
            ?: return mapOf("ok" to false, "error" to "mcp-unavailable")
        return runCall(feature, category, name, rawArgs)
    }

    /** Parses a JSON text into maps, lists, strings, numbers, booleans and null. */
    internal fun parseJson(text: String): Any? = JsonReader(text).parseValue()

    /** Writes maps, lists, strings, numbers, booleans and null as JSON text. */
    internal fun toJson(value: Any?): String = json(value)

    private fun runCall(
        feature: MCPFeature,
        category: String,
        name: String,
        rawArgs: List<Any?>
    ): Map<String, Any?> =
        try {
            val result = dispatchCall(feature, category, name, resolveArgs(rawArgs))
            mapOf("ok" to true, "result" to describe(result))
        } catch (error: Exception) {
            val root = error.cause ?: error
            mapOf("ok" to false, "error" to (root.message ?: root.javaClass.simpleName))
        }

    private fun handle(feature: MCPFeature, exchange: HttpExchange) {
        try {
            val path = exchange.requestURI.path.removePrefix("/mcp").trim('/')
            val method = exchange.requestMethod.uppercase()
            if (method == "OPTIONS") {
                applyCors(exchange)
                exchange.sendResponseHeaders(204, -1)
                return
            }
            when {
                path.isEmpty() && method == "POST" -> handleJsonRpc(feature, exchange)
                path.isEmpty() && method == "GET" ->
                    respond(exchange, 200, catalogJson(feature))
                !path.contains('/') && method == "GET" ->
                    respond(exchange, 200, json(mapOf("category" to path, "calls" to feature.list(path))))
                method == "POST" && path.contains('/') -> {
                    val slash = path.indexOf('/')
                    val category = path.substring(0, slash)
                    val name = java.net.URLDecoder.decode(path.substring(slash + 1), StandardCharsets.UTF_8)
                    val body = exchange.requestBody.readBytes().toString(StandardCharsets.UTF_8)
                    val reply = runCall(feature, category, name, parseArgs(body))
                    respond(exchange, if (reply["ok"] == true) 200 else 400, json(reply))
                }
                else -> respond(
                    exchange,
                    404,
                    json(
                        mapOf(
                            "ok" to false,
                            "error" to "Use GET /mcp, GET /mcp/{category}, POST /mcp/{category}/{name}, or POST /mcp (JSON-RPC MCP)"
                        )
                    )
                )
            }
        } catch (error: Exception) {
            val root = error.cause ?: error
            respond(exchange, 400, json(mapOf("ok" to false, "error" to (root.message ?: root.javaClass.simpleName))))
        } finally {
            exchange.close()
        }
    }

    private fun handleJsonRpc(feature: MCPFeature, exchange: HttpExchange) {
        val rawBody = exchange.requestBody.readBytes().toString(StandardCharsets.UTF_8)
        val trimmed = rawBody.trim()
        if (trimmed.isEmpty()) {
            respondJsonRpc(exchange, jsonRpcError(null, -32700, "Parse error: empty body"))
            return
        }

        val parsed = try {
            JsonReader(trimmed).parseValue()
        } catch (error: Exception) {
            respondJsonRpc(exchange, jsonRpcError(null, -32700, "Parse error: ${error.message}"))
            return
        }

        when (parsed) {
            is Map<*, *> -> dispatchJsonRpcMessage(feature, exchange, parsed)
            is List<*> -> {
                val responses = mutableListOf<Map<String, Any?>>()
                for (item in parsed) {
                    if (item !is Map<*, *>) {
                        responses.add(jsonRpcErrorMap(null, -32600, "Invalid Request: batch item must be an object"))
                        continue
                    }
                    val response = processJsonRpcMessage(feature, item)
                    if (response != null) responses.add(response)
                }
                if (responses.isEmpty()) {
                    respondAccepted(exchange)
                } else {
                    respondJsonRpc(exchange, json(responses))
                }
            }
            else -> respondJsonRpc(exchange, jsonRpcError(null, -32600, "Invalid Request"))
        }
    }

    private fun dispatchJsonRpcMessage(feature: MCPFeature, exchange: HttpExchange, message: Map<*, *>) {
        val response = processJsonRpcMessage(feature, message)
        if (response == null) {
            respondAccepted(exchange)
        } else {
            respondJsonRpc(exchange, json(response))
        }
    }

    /**
     * @return JSON-RPC response map, or null for notifications (no response body / 202).
     */
    private fun processJsonRpcMessage(feature: MCPFeature, message: Map<*, *>): Map<String, Any?>? {
        val jsonrpc = message["jsonrpc"] as? String
        if (jsonrpc != "2.0") {
            return jsonRpcErrorMap(message["id"], -32600, "Invalid Request: jsonrpc must be \"2.0\"")
        }

        val method = message["method"] as? String
        if (method.isNullOrBlank()) {
            return jsonRpcErrorMap(message["id"], -32600, "Invalid Request: method required")
        }

        val id = message["id"]
        val isNotification = !message.containsKey("id") || method.startsWith("notifications/")

        if (isNotification) {
            // Accept and no-op (including notifications/initialized).
            return null
        }

        return try {
            when (method) {
                "initialize" -> jsonRpcResult(id, initializeResult(message["params"]))
                "ping" -> jsonRpcResult(id, emptyMap<String, Any?>())
                "tools/list" -> jsonRpcResult(id, mapOf("tools" to buildTools(feature)))
                "tools/call" -> jsonRpcResult(id, callTool(feature, message["params"]))
                else -> jsonRpcErrorMap(id, -32601, "Method not found: $method")
            }
        } catch (error: Exception) {
            val root = error.cause ?: error
            jsonRpcErrorMap(id, -32603, root.message ?: root.javaClass.simpleName)
        }
    }

    private fun initializeResult(params: Any?): Map<String, Any?> {
        val clientVersion = (params as? Map<*, *>)?.get("protocolVersion") as? String
        val protocolVersion = when (clientVersion) {
            PROTOCOL_VERSION_ALT -> PROTOCOL_VERSION_ALT
            else -> PROTOCOL_VERSION_DEFAULT
        }
        return linkedMapOf(
            "protocolVersion" to protocolVersion,
            "capabilities" to mapOf(
                "tools" to mapOf("listChanged" to false)
            ),
            "serverInfo" to mapOf(
                "name" to SERVER_NAME,
                "version" to "1.0.0"
            )
        )
    }

    private fun buildTools(feature: MCPFeature): List<Map<String, Any?>> {
        val tools = mutableListOf<Map<String, Any?>>()
        tools.add(buildListTool())
        for (category in categories) {
            tools.add(buildCategoryTool(feature, category))
        }
        return tools
    }

    private fun buildListTool(): Map<String, Any?> =
        linkedMapOf(
            "name" to TOOL_LIST,
            "description" to
                "List callable method names for an OMF MCP category. " +
                    "Categories: ${categories.joinToString(", ")}.",
            "inputSchema" to linkedMapOf(
                "type" to "object",
                "properties" to linkedMapOf(
                    "category" to linkedMapOf(
                        "type" to "string",
                        "description" to "Category id (factory, model, project, ...)"
                    )
                ),
                "required" to listOf("category")
            )
        )

    private fun buildCategoryTool(feature: MCPFeature, category: String): Map<String, Any?> {
        val samples = runCatching { feature.list(category) }.getOrElse { emptyList() }.take(3)
        val examples = if (samples.isEmpty()) "none" else samples.joinToString(", ")
        val extra = categoryToolDescriptionExtra(category)
        return linkedMapOf(
            "name" to categoryToolName(category),
            "description" to
                "OMF MagicDraw category '$category'. Pass method name in arguments.name " +
                    "(examples: $examples). Use $TOOL_LIST to list all names. " +
                    "Element refs in args: {\"elementId\":\"...\"}, including inside lists." +
                    if (extra.isBlank()) "" else " $extra",
            "inputSchema" to categoryCallInputSchema()
        )
    }

    private fun categoryToolDescriptionExtra(category: String): String =
        when (category) {
            MCPFeature.CATEGORY_MODEL ->
                "Start from getRoot or project.getCurrent root, then vertical / getElementsByName / set. " +
                    "assignStereotypeIcon(stereotypeId, absoluteIconPath) sets the stereotype Icon attribute " +
                    "(UML Image on the stereotype, not diagram customization)."
            MCPFeature.CATEGORY_DIAGRAM ->
                "create(type, owner elementId, name?) opens the diagram. " +
                    "present(diagramId) shows parts, ports and relations, then auto-layouts the diagram. " +
                    "presentAll() does that for every diagram in the open project. " +
                    "Call present as soon as the diagram and its elements exist. " +
                    "getSelection() returns symbols selected on the active diagram (presentations + model elements)."
            MCPFeature.CATEGORY_BROWSER ->
                "select(elementId) and selectByName({name,type,path?}) set containment-tree selection. " +
                    "getSelection() returns elements currently selected in the containment tree."
            MCPFeature.CATEGORY_PROJECT ->
                "createSysML(name) saves {name}.mdzip in the File > Save directory (recent directory, not the user-home folder). " +
                    "Default async:true returns status accepted immediately. " +
                    "getAsyncStatus becomes ready=true as soon as the project is open (save may still finish). " +
                    "Pass {\"async\":false} to block until complete. create/open behave the same. " +
                    "A second createSysML for an already open name returns that project."
            MCPFeature.CATEGORY_SIMULATION ->
                "run(elementId) starts Magic Model Analyst on a state machine or behavior (simulateAsync)."
            else -> ""
        }

    private fun categoryCallInputSchema(): Map<String, Any?> =
        linkedMapOf(
            "type" to "object",
            "properties" to linkedMapOf(
                "name" to linkedMapOf(
                    "type" to "string",
                    "description" to "Method name within the category (e.g. SysMLFactory.createPackage, getCurrent)"
                ),
                "args" to linkedMapOf(
                    "type" to "array",
                    "items" to emptyMap<String, Any?>(),
                    "description" to "Optional positional arguments"
                )
            ),
            "required" to listOf("name")
        )

    private fun categoryToolName(category: String): String = "omf_$category"

    private fun categoryFromToolName(toolName: String): String? {
        if (!toolName.startsWith("omf_")) return null
        val category = toolName.removePrefix("omf_")
        return if (category in categories) category else null
    }

    private fun callTool(feature: MCPFeature, params: Any?): Map<String, Any?> {
        val map = params as? Map<*, *>
            ?: return toolErrorResult("tools/call requires params object with name and arguments")
        val toolName = map["name"] as? String
            ?: return toolErrorResult("tools/call requires params.name")
        val arguments = map["arguments"] as? Map<*, *>
            ?: return toolErrorResult("tools/call requires arguments object")

        return try {
            when (toolName) {
                TOOL_LIST -> callListTool(feature, arguments)
                else -> {
                    val category = categoryFromToolName(toolName)
                        ?: return toolErrorResult("Unknown tool: $toolName")
                    callCategoryTool(feature, category, arguments)
                }
            }
        } catch (error: Exception) {
            val root = error.cause ?: error
            toolErrorResult(root.message ?: root.javaClass.simpleName)
        }
    }

    private fun callListTool(feature: MCPFeature, arguments: Map<*, *>): Map<String, Any?> {
        val category = arguments["category"] as? String
            ?: return toolErrorResult("$TOOL_LIST requires arguments.category")
        val names = onMagicDrawThread { feature.list(category) }
        return toolSuccessResult(describe(names))
    }

    private fun callCategoryTool(
        feature: MCPFeature,
        category: String,
        arguments: Map<*, *>
    ): Map<String, Any?> {
        val methodName = arguments["name"] as? String
            ?: return toolErrorResult("${categoryToolName(category)} requires arguments.name")
        val argsList = when (val nested = arguments["args"]) {
            is List<*> -> nested
            null -> emptyList<Any?>()
            else -> return toolErrorResult("arguments.args must be an array when provided")
        }
        val args = resolveArgs(argsList)
        val result = dispatchCall(feature, category, methodName, args)
        return toolSuccessResult(describe(result))
    }

    private fun toolSuccessResult(payload: Any?): Map<String, Any?> =
        linkedMapOf(
            "content" to listOf(
                linkedMapOf(
                    "type" to "text",
                    "text" to json(payload)
                )
            ),
            "isError" to false
        )

    private fun toolErrorResult(message: String): Map<String, Any?> =
        linkedMapOf(
            "content" to listOf(
                linkedMapOf(
                    "type" to "text",
                    "text" to message
                )
            ),
            "isError" to true
        )

    private fun jsonRpcResult(id: Any?, result: Any?): Map<String, Any?> =
        linkedMapOf(
            "jsonrpc" to "2.0",
            "id" to id,
            "result" to result
        )

    private fun jsonRpcErrorMap(id: Any?, code: Int, message: String): Map<String, Any?> =
        linkedMapOf(
            "jsonrpc" to "2.0",
            "id" to id,
            "error" to linkedMapOf(
                "code" to code,
                "message" to message
            )
        )

    private fun jsonRpcError(id: Any?, code: Int, message: String): String =
        json(jsonRpcErrorMap(id, code, message))

    private fun catalogJson(feature: MCPFeature): String {
        val calls = linkedMapOf<String, Any?>()
        for (category in categories) {
            calls[category] = runCatching { feature.list(category) }.getOrElse { listOf<String>() }
        }
        return json(mapOf("ok" to true, "base" to "http://127.0.0.1:$DEFAULT_PORT/mcp", "calls" to calls))
    }

    private fun resolveArgs(raw: List<Any?>): Array<Any?> =
        raw.map { resolveArg(it) }.toTypedArray()

    private fun resolveArg(value: Any?): Any? = when (value) {
        is Map<*, *> -> {
            val elementId = value["elementId"] as? String
            if (elementId != null) {
                OMFUtils.getProject()?.getElementByID(elementId)
                    ?: throw IllegalArgumentException("No element for id $elementId")
            } else {
                value
            }
        }
        is List<*> -> value.map { resolveArg(it) }
        else -> value
    }

    private fun parseArgs(body: String): List<Any?> {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) return emptyList()
        val parsed = JsonReader(trimmed).parseValue()
        return when (parsed) {
            is List<*> -> parsed
            is Map<*, *> -> {
                val args = parsed["args"]
                if (args is List<*>) args else emptyList()
            }
            else -> throw IllegalArgumentException("Body must be a JSON array or {\"args\":[...]}")
        }
    }

    private fun describe(value: Any?): Any? = when (value) {
        null -> null
        is Element -> mapOf("id" to value.getID(), "humanName" to value.humanName)
        is Color -> value.rgb
        is Map<*, *> -> value.entries.associate { (key, entryValue) ->
            key.toString() to describe(entryValue)
        }
        is Array<*> -> value.map { describe(it) }
        is Iterable<*> -> value.map { describe(it) }
        is Number, is Boolean, is String -> value
        else -> value.toString()
    }

    /**
     * Status reads stay off the EDT so a poll is not queued behind project creation.
     * Other calls still run on the EDT.
     */
    private fun dispatchCall(
        feature: MCPFeature,
        category: String,
        name: String,
        args: Array<Any?>
    ): Any? {
        if (isAsyncStatusRead(category, name)) {
            return feature.call(category, name, *args)
        }
        return onMagicDrawThread { feature.call(category, name, *args) }
    }

    private fun isAsyncStatusRead(category: String, name: String): Boolean =
        category.equals(MCPFeature.CATEGORY_PROJECT, ignoreCase = true) &&
            name.equals("getAsyncStatus", ignoreCase = true)

    private fun <T> onMagicDrawThread(block: () -> T): T {
        if (SwingUtilities.isEventDispatchThread()) return block()
        var result: T? = null
        var failure: Throwable? = null
        SwingUtilities.invokeAndWait {
            try {
                result = block()
            } catch (thrown: Throwable) {
                failure = thrown
            }
        }
        failure?.let { throw it }
        @Suppress("UNCHECKED_CAST")
        return result as T
    }

    private fun respondAccepted(exchange: HttpExchange) {
        exchange.sendResponseHeaders(202, -1)
    }

    private fun respondJsonRpc(exchange: HttpExchange, body: String) {
        respond(exchange, 200, body)
    }

    private fun applyCors(exchange: HttpExchange) {
        exchange.responseHeaders.add("Access-Control-Allow-Origin", "*")
        exchange.responseHeaders.add("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
        exchange.responseHeaders.add("Access-Control-Allow-Headers", "Content-Type")
        exchange.responseHeaders.add("Access-Control-Allow-Private-Network", "true")
    }

    private fun respond(exchange: HttpExchange, status: Int, body: String) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        applyCors(exchange)
        exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    private fun json(value: Any?): String = buildString { writeJson(value) }

    private fun StringBuilder.writeJson(value: Any?) {
        when (value) {
            null -> append("null")
            is String -> append('"').append(escape(value)).append('"')
            is Boolean, is Int, is Long, is Double, is Float -> append(value.toString())
            is Map<*, *> -> {
                append('{')
                value.entries.forEachIndexed { index, entry ->
                    if (index > 0) append(',')
                    append('"').append(escape(entry.key.toString())).append("\":")
                    writeJson(entry.value)
                }
                append('}')
            }
            is Iterable<*> -> {
                append('[')
                value.forEachIndexed { index, item ->
                    if (index > 0) append(',')
                    writeJson(item)
                }
                append(']')
            }
            else -> append('"').append(escape(value.toString())).append('"')
        }
    }

    private fun escape(text: String): String = buildString(text.length) {
        for (char in text) {
            when (char) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(char)
            }
        }
    }
}

/** Minimal JSON reader for MCP request bodies (objects, arrays, strings, numbers, booleans, null). */
private class JsonReader(private val text: String) {
    private var index = 0

    fun parseValue(): Any? {
        skip()
        if (index >= text.length) throw IllegalArgumentException("Empty JSON")
        return when (text[index]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't' -> literal("true", true)
            'f' -> literal("false", false)
            'n' -> literal("null", null)
            else -> parseNumber()
        }
    }

    private fun parseObject(): Map<String, Any?> {
        expect('{')
        val map = linkedMapOf<String, Any?>()
        skip()
        if (peek('}')) {
            index++
            return map
        }
        while (index < text.length) {
            skip()
            val key = parseString()
            skip()
            expect(':')
            map[key] = parseValue()
            skip()
            when {
                peek(',') -> index++
                peek('}') -> {
                    index++
                    return map
                }
                else -> throw IllegalArgumentException("Malformed JSON object")
            }
        }
        throw IllegalArgumentException("Unclosed JSON object")
    }

    private fun parseArray(): List<Any?> {
        expect('[')
        val list = mutableListOf<Any?>()
        skip()
        if (peek(']')) {
            index++
            return list
        }
        while (index < text.length) {
            list.add(parseValue())
            skip()
            when {
                peek(',') -> index++
                peek(']') -> {
                    index++
                    return list
                }
                else -> throw IllegalArgumentException("Malformed JSON array")
            }
        }
        throw IllegalArgumentException("Unclosed JSON array")
    }

    private fun parseString(): String {
        expect('"')
        val out = StringBuilder()
        while (index < text.length) {
            val char = text[index++]
            when (char) {
                '"' -> return out.toString()
                '\\' -> {
                    if (index >= text.length) break
                    out.append(
                        when (val escaped = text[index++]) {
                            '"', '\\', '/' -> escaped
                            'n' -> '\n'
                            'r' -> '\r'
                            't' -> '\t'
                            else -> escaped
                        }
                    )
                }
                else -> out.append(char)
            }
        }
        throw IllegalArgumentException("Unclosed JSON string")
    }

    private fun parseNumber(): Number {
        val start = index
        if (peek('-')) index++
        while (index < text.length && (text[index].isDigit() || text[index] in ".eE+-")) index++
        val token = text.substring(start, index)
        // Int when it fits (what the tools expect), Long for timestamps in milliseconds.
        return token.toIntOrNull() ?: token.toLongOrNull() ?: token.toDouble()
    }

    private fun literal(token: String, value: Any?): Any? {
        if (!text.startsWith(token, index)) throw IllegalArgumentException("Expected $token")
        index += token.length
        return value
    }

    private fun expect(char: Char) {
        skip()
        if (index >= text.length || text[index] != char) {
            throw IllegalArgumentException("Expected '$char'")
        }
        index++
    }

    private fun peek(char: Char): Boolean = index < text.length && text[index] == char

    private fun skip() {
        while (index < text.length && text[index].isWhitespace()) index++
    }
}
