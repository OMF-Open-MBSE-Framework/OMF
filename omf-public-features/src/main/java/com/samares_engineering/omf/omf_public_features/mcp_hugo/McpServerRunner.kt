package com.samares_engineering.omf.omf_public_features.mcp_hugo

import com.samares_engineering.omf.omf_core_framework.errormanagement2.logging.OMFLogger
import com.samares_engineering.omf.omf_core_framework.errormanagement2.logging.log.OMFLogLevel
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.call
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.response.respond
import io.modelcontextprotocol.kotlin.sdk.server.mcpStreamableHttp

/**
 * Lifecycle of the embedded Ktor (CIO) server hosting the MCP Streamable HTTP endpoint.
 *
 * - Binds to 127.0.0.1 only. The SDK's DNS-rebinding protection (Host/Origin must be localhost) stays enabled.
 * - Optional bearer token checked on every request to the MCP path.
 * - [applyOptions] is the single place that reads the env options; it is called from the MagicDraw startup hook,
 *   from the option listener (user pressed OK in the Options dialog) and from the Restart menu action.
 * - OMF has no plugin-shutdown callback (`AOMFPlugin.close()` never unregisters features), so a JVM shutdown hook
 *   stops the server when MagicDraw exits.
 */
class McpServerRunner(private val feature: McpServerFeature) {

    @Volatile private var engine: EmbeddedServer<*, *>? = null
    @Volatile private var runningPort: Int = -1
    @Volatile private var runningToken: String = ""
    @Volatile var magicDrawStarted: Boolean = false
    private val lock = Any()

    init {
        Runtime.getRuntime().addShutdownHook(Thread({ runCatching { stop(quiet = true) } }, "omf-mcp-server-shutdown"))
    }

    fun isRunning(): Boolean = engine != null

    fun url(): String = "http://$HOST:${if (runningPort > 0) runningPort else feature.getEnvOptionsHelper().port}$MCP_PATH"

    /** Start, stop or restart the server so that it matches the current env options. Idempotent. */
    fun applyOptions(forceRestart: Boolean = false) {
        synchronized(lock) {
            val options = feature.getEnvOptionsHelper()
            val enabled = options.enabled
            val port = options.port
            val token = options.token
            when {
                !enabled -> if (isRunning()) stop()
                !isRunning() -> start(port, token)
                forceRestart || port != runningPort || token != runningToken -> {
                    stop()
                    start(port, token)
                }
            }
        }
    }

    fun start(port: Int, token: String) {
        synchronized(lock) {
            if (engine != null) return
            // Ktor/kotlinx service lookups and worker threads must see the plugin classloader, not MagicDraw's.
            val previousClassLoader = Thread.currentThread().contextClassLoader
            Thread.currentThread().contextClassLoader = McpServerRunner::class.java.classLoader
            try {
                val server = embeddedServer(CIO, host = HOST, port = port) { configureMcp(token) }
                server.start(wait = false)
                engine = server
                runningPort = port
                runningToken = token
                val authNote = if (token.isEmpty()) " (no bearer token configured: protected only by the localhost bind)" else " (bearer token required)"
                OMFLogger.logToUIConsole("[MCP] server listening on ${url()}$authNote", OMFLogLevel.INFO)
            } catch (e: Exception) {
                engine = null
                OMFLogger.errorToNotification("[MCP] could not start the MCP server on port $port: ${e.message}")
                OMFLogger.logToSystemConsole("[MCP] start failure: $e", OMFLogLevel.ERROR)
            } finally {
                Thread.currentThread().contextClassLoader = previousClassLoader
            }
        }
    }

    fun stop(quiet: Boolean = false) {
        synchronized(lock) {
            val server = engine ?: return
            engine = null
            runCatching { server.stop(gracePeriodMillis = 500, timeoutMillis = 2000) }
            if (!quiet) OMFLogger.logToUIConsole("[MCP] server stopped (was ${url()})", OMFLogLevel.INFO)
            runningPort = -1
            runningToken = ""
        }
    }

    private fun Application.configureMcp(token: String) {
        if (token.isNotEmpty()) {
            intercept(ApplicationCallPipeline.Plugins) {
                if (call.request.headers[HttpHeaders.Authorization] != "Bearer $token") {
                    call.respond(HttpStatusCode.Unauthorized, "Missing or invalid bearer token")
                    finish()
                }
            }
        }
        // The block is invoked once per MCP session (each `initialize`); a fresh Server per session is cheap.
        mcpStreamableHttp(path = MCP_PATH) { McpServerBuilder.build(feature) }
    }

    companion object {
        const val HOST = "127.0.0.1"
        const val MCP_PATH = "/mcp"
    }
}
