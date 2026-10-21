/*******************************************************************************
 * @copyright Copyright (c) 2022-2026 Samares-Engineering
 * @Licence: EPL 2.0
 ******************************************************************************/

package com.samares_engineering.omf.omf_core_framework.feature.mcp

import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Extension point that lets a plugin add its own MCP tools next to the built-in ones.
 *
 * A tool is addressed like the built-in ones, by `category` and `name`, and may live in an existing
 * category (for example `simulation`) or in a new one. Registered tools are listed by
 * `GET /mcp` and `tools/list` and called through `tools/call`, the same way as built-in tools.
 *
 * Register from a feature's start hook and unregister when the feature stops:
 *
 * ```
 * MCPToolExtensions.register("simulation", "openPasture") { args -> ... }
 * ```
 */
object MCPToolExtensions {

    /** A plugin-provided MCP tool. */
    fun interface Handler {
        fun invoke(args: Array<out Any?>): Any?
    }

    private val handlers = ConcurrentHashMap<String, ConcurrentHashMap<String, Handler>>()

    /** Adds or replaces the tool [name] of [category]. */
    fun register(category: String, name: String, handler: Handler) {
        handlers.computeIfAbsent(normalize(category)) { ConcurrentHashMap() }[name.trim()] = handler
    }

    /** Removes the tool [name] of [category]; does nothing when it is not registered. */
    fun unregister(category: String, name: String) {
        handlers[normalize(category)]?.remove(name.trim())
    }

    /** Names of the plugin tools registered in [category]. */
    fun names(category: String): List<String> =
        handlers[normalize(category)]?.keys?.sorted() ?: emptyList()

    /** The plugin tool [name] of [category], or `null`. Names are matched ignoring case. */
    fun find(category: String, name: String): Handler? {
        val tools = handlers[normalize(category)] ?: return null
        val wanted = name.trim()
        return tools[wanted] ?: tools.entries.firstOrNull { it.key.equals(wanted, ignoreCase = true) }?.value
    }

    /**
     * Runs [block] inside a MagicDraw session on the open project, so a plugin tool can change the model.
     * Failures reach the MCP caller as an error instead of being swallowed.
     */
    fun <T> inSession(sessionName: String, block: () -> T): T =
        McpSessionExecutor.execute(sessionName, block)

    private fun normalize(category: String): String = category.trim().lowercase(Locale.ROOT)
}
