package com.samares_engineering.omf.omf_public_features.mcp

import com.nomagic.magicdraw.core.Project
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Element
import com.samares_engineering.omf.omf_core_framework.errormanagement2.logging.OMFLogger
import com.samares_engineering.omf.omf_core_framework.errormanagement2.logging.log.OMFLogLevel
import com.samares_engineering.omf.omf_core_framework.utils.OMFUtils
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import io.modelcontextprotocol.kotlin.sdk.types.ToolAnnotations
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

private val toolJson = Json { encodeDefaults = false }

/**
 * Registers a tool whose body runs on the MagicDraw UI thread ([ModelThread]) and, for `write = true`, inside one
 * undoable MagicDraw session named after the tool ([McpSessionExecutor]). Any failure becomes an `isError` result
 * carrying the message, so the agent can react instead of silently receiving nothing.
 */
fun Server.modelTool(
    name: String,
    description: String,
    schema: ToolSchema = ToolSchema(),
    write: Boolean = false,
    handler: (JsonObject) -> JsonElement,
) {
    addTool(
        name = name,
        description = description,
        inputSchema = schema,
        toolAnnotations = ToolAnnotations(readOnlyHint = !write, destructiveHint = write),
    ) { request ->
        val args = request.arguments ?: JsonObject(emptyMap())
        try {
            val result = if (write) {
                ModelThread.write { McpSessionExecutor.inSession("MCP: $name") { handler(args) } }
            } else {
                ModelThread.read { handler(args) }
            }
            CallToolResult(content = listOf(TextContent(toolJson.encodeToString(JsonElement.serializer(), result))))
        } catch (e: CancellationException) {
            throw e
        } catch (e: McpToolException) {
            CallToolResult(content = listOf(TextContent(e.message ?: "Tool error")), isError = true)
        } catch (e: Throwable) {
            OMFLogger.logToSystemConsole("[MCP] tool '$name' failed: $e", OMFLogLevel.ERROR)
            e.printStackTrace()
            CallToolResult(content = listOf(TextContent("${e::class.simpleName}: ${e.message}")), isError = true)
        }
    }
}

/** Small DSL producing the JSON Schema `inputSchema` of a tool. */
class SchemaBuilder {
    private val properties = linkedMapOf<String, JsonElement>()
    private val required = mutableListOf<String>()

    fun string(name: String, description: String, required: Boolean = false) =
        property(name, "string", description, required)

    fun integer(name: String, description: String, required: Boolean = false) =
        property(name, "integer", description, required)

    fun boolean(name: String, description: String, required: Boolean = false) =
        property(name, "boolean", description, required)

    /** A value whose JSON type depends on the target (string, number or boolean). */
    fun any(name: String, description: String, required: Boolean = false) {
        properties[name] = buildJsonObject { put("description", description) }
        if (required) this.required += name
    }

    private fun property(name: String, type: String, description: String, isRequired: Boolean) {
        properties[name] = buildJsonObject {
            put("type", type)
            put("description", description)
        }
        if (isRequired) required += name
    }

    fun build(): ToolSchema = ToolSchema(
        properties = JsonObject(properties),
        required = required.takeIf { it.isNotEmpty() },
    )
}

fun toolSchema(block: SchemaBuilder.() -> Unit): ToolSchema = SchemaBuilder().apply(block).build()

// ---- argument accessors --------------------------------------------------------------------------------------------

fun JsonObject.optionalString(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() }

fun JsonObject.requiredString(key: String): String =
    optionalString(key) ?: throw McpToolException("Missing required argument '$key'.")

fun JsonObject.optionalInt(key: String, default: Int): Int = (this[key] as? JsonPrimitive)?.intOrNull ?: default

fun JsonObject.optionalBoolean(key: String, default: Boolean): Boolean =
    (this[key] as? JsonPrimitive)?.booleanOrNull ?: default

// ---- model accessors -------------------------------------------------------------------------------------------------

object McpModel {
    fun requireProject(): Project =
        OMFUtils.getProject() ?: throw McpToolException("No project is open in MagicDraw. Open a project first.")

    fun requireElement(id: String): Element =
        requireProject().getElementByID(id) as? Element
            ?: throw McpToolException(
                "No element with id '$id' in the active project. Ids come from get_root, get_children or find_elements."
            )
}
