package com.samares_engineering.omf.omf_public_features.mcp_hugo

import com.nomagic.magicdraw.core.Project
import com.nomagic.uml2.ext.jmi.helpers.StereotypesHelper
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Element
import com.nomagic.uml2.ext.magicdraw.mdprofiles.Stereotype
import com.samares_engineering.omf.omf_core_framework.errormanagement2.logging.OMFLogger
import com.samares_engineering.omf.omf_core_framework.errormanagement2.logging.log.OMFLogLevel
import com.samares_engineering.omf.omf_core_framework.utils.LockerManager
import com.samares_engineering.omf.omf_core_framework.utils.OMFUtils
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.ContentBlock
import io.modelcontextprotocol.kotlin.sdk.types.ImageContent
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import io.modelcontextprotocol.kotlin.sdk.types.ToolAnnotations
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.util.Base64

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
) = contentTool(name, description, schema, write) { args ->
    listOf(TextContent(toolJson.encodeToString(JsonElement.serializer(), handler(args))))
}

/** A binary image produced by a tool, returned to the agent as MCP image content plus a JSON text block. */
class McpImage(val bytes: ByteArray, val mimeType: String, val info: JsonObject)

/** Like [modelTool] (read-only) but the handler produces an image. */
fun Server.imageTool(
    name: String,
    description: String,
    schema: ToolSchema = ToolSchema(),
    handler: (JsonObject) -> McpImage,
) = contentTool(name, description, schema, write = false) { args ->
    val image = handler(args)
    listOf(
        ImageContent(data = Base64.getEncoder().encodeToString(image.bytes), mimeType = image.mimeType),
        TextContent(toolJson.encodeToString(JsonElement.serializer(), image.info)),
    )
}

private fun Server.contentTool(
    name: String,
    description: String,
    schema: ToolSchema,
    write: Boolean,
    handler: (JsonObject) -> List<ContentBlock>,
) {
    addTool(
        name = name,
        description = description,
        inputSchema = schema,
        toolAnnotations = ToolAnnotations(readOnlyHint = !write, destructiveHint = write),
    ) { request ->
        val args = request.arguments ?: JsonObject(emptyMap())
        try {
            val content = if (write) {
                ModelThread.write { McpSessionExecutor.inSession("MCP: $name") { handler(args) } }
            } else {
                ModelThread.read { handler(args) }
            }
            CallToolResult(content = content)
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

    fun stringArray(name: String, description: String, required: Boolean = false) {
        properties[name] = buildJsonObject {
            put("type", "array")
            put("description", description)
            putJsonObject("items") { put("type", "string") }
        }
        if (required) this.required += name
    }

    /** A value whose JSON type depends on the target (string, number, boolean, array or null). */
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

fun JsonObject.optionalStringList(key: String): List<String>? = when (val value = this[key]) {
    null -> null
    is JsonArray -> value.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
    is JsonPrimitive -> value.contentOrNull?.let { listOf(it) }
    else -> throw McpToolException("Argument '$key' must be an array of strings.")
}

fun JsonObject.requiredStringList(key: String): List<String> =
    optionalStringList(key)?.takeIf { it.isNotEmpty() } ?: throw McpToolException("Missing required argument '$key'.")

// ---- model accessors -------------------------------------------------------------------------------------------------

object McpModel {
    fun requireProject(): Project =
        OMFUtils.getProject() ?: throw McpToolException("No project is open in MagicDraw. Open a project first.")

    fun requireElement(id: String): Element =
        requireProject().getElementByID(id) as? Element
            ?: throw McpToolException(
                "No element with id '$id' in the active project. Ids come from get_root, get_children or find_elements."
            )

    /** Fails with a clear message when the element is read-only or locked by someone else (Teamwork Cloud). */
    fun ensureEditable(element: Element, role: String = "element") {
        val editable = runCatching { LockerManager.withProject(requireProject()).canEdit(element) }
            .getOrElse { element.isEditable }
        if (!editable) {
            throw McpToolException(
                "The $role '${ElementJson.nameOf(element)}' (${element.id}) is read-only or locked by another user."
            )
        }
    }

    /** Finds a stereotype by name (case-insensitive) in the profiles used by the project, optionally within one profile. */
    fun findStereotype(name: String, profileName: String? = null): Stereotype {
        val candidates = StereotypesHelper.getAllStereotypes(requireProject())
            .filter { it.name.equals(name, ignoreCase = true) }
            .filter { profileName == null || it.profile?.name.equals(profileName, ignoreCase = true) }
        return when (candidates.size) {
            0 -> throw McpToolException(
                "Stereotype '$name' was not found in the profiles used by the project" +
                    (profileName?.let { " (profile '$it')" } ?: "") + ". Use list_stereotypes to see the available ones."
            )
            1 -> candidates.single()
            else -> candidates.firstOrNull { it.profile?.name == "SysML" }
                ?: throw McpToolException(
                    "Several stereotypes are named '$name' (profiles: ${candidates.map { it.profile?.name }}). " +
                        "Pass 'profile' to disambiguate."
                )
        }
    }
}
