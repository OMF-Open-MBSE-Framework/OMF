package com.samares_engineering.omf.omf_public_features.mcp_hugo.tools

import com.nomagic.ci.persistence.local.query.CloseableIterator
import com.nomagic.magicdraw.uml.ClassTypes
import com.nomagic.magicdraw.uml.Finder
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Element
import com.samares_engineering.omf.omf_public_features.mcp_hugo.ElementJson
import com.samares_engineering.omf.omf_public_features.mcp_hugo.McpModel
import com.samares_engineering.omf.omf_public_features.mcp_hugo.McpToolException
import com.samares_engineering.omf.omf_public_features.mcp_hugo.modelTool
import com.samares_engineering.omf.omf_public_features.mcp_hugo.optionalBoolean
import com.samares_engineering.omf.omf_public_features.mcp_hugo.optionalInt
import com.samares_engineering.omf.omf_public_features.mcp_hugo.optionalString
import com.samares_engineering.omf.omf_public_features.mcp_hugo.requiredString
import com.samares_engineering.omf.omf_public_features.mcp_hugo.toolSchema
import io.modelcontextprotocol.kotlin.sdk.server.Server
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** Read-only element tools: get, children (paged), search. */
object ElementReadTools {
    const val DEFAULT_LIMIT = 50
    const val MAX_LIMIT = 200

    fun register(server: Server) {
        server.modelTool(
            name = "get_element",
            description = "Details of one element by id: summary fields, documentation and optionally its raw " +
                "attributes (includeAttributes).",
            schema = toolSchema {
                string("id", "MagicDraw element id", required = true)
                boolean("includeAttributes", "Also return raw UML attributes and single-valued references (default false)")
            },
        ) { args ->
            val element = McpModel.requireElement(args.requiredString("id"))
            ElementJson.detail(element, includeAttributes = args.optionalBoolean("includeAttributes", false))
        }

        server.modelTool(
            name = "get_children",
            description = "Direct owned elements of an element, paged (offset/limit, max 200). Optional metaclass " +
                "filter (e.g. Package, Class, Property). Never recursive: walk the tree page by page.",
            schema = toolSchema {
                string("id", "Id of the owner element (use rootId from get_status for the top level)", required = true)
                integer("offset", "Index of the first child to return (default 0)")
                integer("limit", "Maximum number of children to return (default 50, max 200)")
                string("metaclass", "Only return children of this metaclass short name (e.g. Class)")
            },
        ) { args ->
            val owner = McpModel.requireElement(args.requiredString("id"))
            val offset = args.optionalInt("offset", 0).coerceAtLeast(0)
            val limit = args.optionalInt("limit", DEFAULT_LIMIT).coerceIn(1, MAX_LIMIT)
            val metaclass = args.optionalString("metaclass")
            val children = owner.ownedElement
                .filter { metaclass == null || it.classType.simpleName.equals(metaclass, ignoreCase = true) }
            val pageItems = children.drop(offset).take(limit).map(ElementJson::summary)
            ElementJson.page(pageItems, total = children.size, offset = offset, limit = limit)
        }

        server.modelTool(
            name = "find_elements",
            description = "Search elements under a scope (default: whole model) by name substring (case-insensitive), " +
                "metaclass short name and/or applied stereotype name. At least one filter is required. Returns up to " +
                "limit summaries and a truncated flag. For SysML blocks use metaclass Class + stereotype Block.",
            schema = toolSchema {
                string("name", "Substring of the element name, case-insensitive")
                string("metaclass", "UML metaclass short name, e.g. Class, Package, Property, Port, Requirement")
                string("stereotype", "Name of an applied stereotype, e.g. Block, Requirement, PartProperty")
                string("scopeId", "Id of the element to search under (default: the primary model)")
                integer("limit", "Maximum number of results (default 50, max 200)")
            },
        ) { args ->
            val name = args.optionalString("name")?.lowercase()
            val metaclass = args.optionalString("metaclass")
            val stereotype = args.optionalString("stereotype")
            if (name == null && metaclass == null && stereotype == null) {
                throw McpToolException("Provide at least one of name, metaclass or stereotype.")
            }
            val limit = args.optionalInt("limit", DEFAULT_LIMIT).coerceIn(1, MAX_LIMIT)
            val scope = args.optionalString("scopeId")?.let(McpModel::requireElement) ?: McpModel.requireProject().primaryModel
            val metaClass = metaclass?.let { resolveMetaclass(it) }

            val iterator: CloseableIterator<Element> = if (metaClass != null) {
                Finder.byTypeRecursively().iterator<Element>(scope, arrayOf<Class<*>>(metaClass), true)
            } else {
                Finder.byScope().iterator<Element>(scope)
            }
            val results = mutableListOf<JsonObject>()
            var truncated = false
            try {
                while (iterator.hasNext()) {
                    val element = iterator.next()
                    if (name != null && !ElementJson.nameOf(element).lowercase().contains(name)) continue
                    if (stereotype != null && element.appliedStereotype.none { it.name.equals(stereotype, ignoreCase = true) }) continue
                    if (results.size >= limit) {
                        truncated = true
                        break
                    }
                    results += ElementJson.summary(element)
                }
            } finally {
                iterator.close()
            }
            buildJsonObject {
                putJsonArray("items") { results.forEach { add(it) } }
                put("count", results.size)
                put("truncated", truncated)
            }
        }
    }

    fun resolveMetaclass(shortName: String): Class<*> =
        ClassTypes.getClassTypeForShortNames(listOf(shortName)).firstOrNull()
            ?: throw McpToolException(
                "Unknown metaclass '$shortName'. Use UML short names such as Class, Package, Property, Port, Dependency."
            )
}
