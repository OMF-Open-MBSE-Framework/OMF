package com.samares_engineering.omf.omf_public_features.mcp

import com.samares_engineering.omf.omf_public_features.mcp.tools.ElementEditTools
import com.samares_engineering.omf.omf_public_features.mcp.tools.ElementReadTools
import com.samares_engineering.omf.omf_public_features.mcp.tools.OptionTools
import com.samares_engineering.omf.omf_public_features.mcp.tools.ProjectTools
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.server.ServerOptions
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.ReadResourceResult
import io.modelcontextprotocol.kotlin.sdk.types.ServerCapabilities
import io.modelcontextprotocol.kotlin.sdk.types.TextResourceContents

/**
 * Builds the MCP [Server] (capabilities, instructions, tools, resources). This file and [McpToolSupport] are the only
 * places touching SDK types, so SDK upgrades stay contained.
 */
object McpServerBuilder {
    const val GUIDE_URI = "omf://guide"

    fun build(feature: McpServerFeature): Server {
        val server = Server(
            serverInfo = Implementation(
                name = "omf-magicdraw",
                version = McpServerFeature.VERSION,
                title = "OMF MagicDraw MCP server",
            ),
            options = ServerOptions(
                capabilities = ServerCapabilities(
                    tools = ServerCapabilities.Tools(listChanged = false),
                    resources = ServerCapabilities.Resources(listChanged = false, subscribe = false),
                ),
            ),
            instructions = INSTRUCTIONS,
        )
        ProjectTools.register(server, feature)
        ElementReadTools.register(server)
        ElementEditTools.register(server)
        OptionTools.register(server, feature)
        server.addResource(
            uri = GUIDE_URI,
            name = "OMF MagicDraw MCP guide",
            description = "How to navigate and edit a MagicDraw/Cameo model through this server.",
            mimeType = "text/markdown",
        ) {
            ReadResourceResult(contents = listOf(TextResourceContents(text = GUIDE, uri = GUIDE_URI, mimeType = "text/markdown")))
        }
        return server
    }

    private val INSTRUCTIONS = """
        You are connected to a running MagicDraw/Cameo instance through the Open MBSE Framework (OMF).
        Element ids are opaque MagicDraw ids and the only valid handles: never guess or fabricate one.
        Start with get_status, then get_root and get_children (paged, never recursive); use find_elements to search.
        Each write tool runs in one undoable MagicDraw session; writes fail on read-only or locked elements.
        SysML "Block" is a UML Class with the «Block» stereotype: use metaclass "Class" + stereotype "Block" to search,
        and type "Block" with create_element to create one. Read the omf://guide resource for details.
    """.trimIndent()

    private val GUIDE = """
        # OMF MagicDraw MCP server

        ## Workflow
        1. `get_status` tells you whether a project is open and gives `rootId`.
        2. `get_root` / `get_children` walk the containment tree page by page (`offset`, `limit`, `nextOffset`).
        3. `find_elements` searches by name substring, metaclass and/or stereotype under an optional scope element.
        4. `get_element` returns documentation; add `includeAttributes: true` for raw attributes.
        5. `create_element`, `update_element`, `delete_element` edit the model; each call is one undoable session.
        6. `undo` reverts the last session, which may be a user edit: tell the user before using it.

        ## Identity and naming
        - `id`: MagicDraw element id, stable for the life of the element. Always pass ids, never names, to tools.
        - `metaclass`: UML/MagicDraw metaclass short name (`Class`, `Package`, `Property`, `Port`, `Connector`,
          `Dependency`, `Comment`...). SysML concepts are stereotypes on UML metaclasses: Block = `Class` + «Block»,
          Requirement = `Class` + «Requirement», part property = `Property` + «PartProperty».
        - `create_element.type`: `Block`, `InterfaceBlock`, `ConstraintBlock`, `Package`, `Class`, `PartProperty`,
          `ValueProperty`, `ProxyPort`, `Activity`, `Signal`, or any UML metaclass name (created via the elements
          factory). Pass `stereotype` to apply a stereotype by name.

        ## Limits
        - Lists are paged; default 50, maximum 200 per call. Documentation is truncated at 2000 characters.
        - Every tool runs on the MagicDraw UI thread: keep searches scoped (`scopeId`) on large models.
        - Options: `get_env_options` / `set_env_option` read and write the plugin's environment options.
          Password options cannot be read or written. Changing the MCP server's own options takes effect on the next
          restart (Restart MCP Server menu action or Options dialog OK).
    """.trimIndent()
}
