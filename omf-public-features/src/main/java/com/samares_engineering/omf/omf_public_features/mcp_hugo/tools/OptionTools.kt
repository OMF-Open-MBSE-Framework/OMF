package com.samares_engineering.omf.omf_public_features.mcp_hugo.tools

import com.nomagic.magicdraw.properties.BooleanProperty
import com.nomagic.magicdraw.properties.NumberProperty
import com.nomagic.magicdraw.properties.PasswordProperty
import com.nomagic.magicdraw.properties.Property
import com.samares_engineering.omf.omf_public_features.mcp_hugo.McpServerFeature
import com.samares_engineering.omf.omf_public_features.mcp_hugo.McpToolException
import com.samares_engineering.omf.omf_public_features.mcp_hugo.modelTool
import com.samares_engineering.omf.omf_public_features.mcp_hugo.optionalString
import com.samares_engineering.omf.omf_public_features.mcp_hugo.requiredString
import com.samares_engineering.omf.omf_public_features.mcp_hugo.toolSchema
import io.modelcontextprotocol.kotlin.sdk.server.Server
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** Configuration tools: the plugin's environment options and the OMF feature list. */
object OptionTools {

    fun register(server: Server, feature: McpServerFeature) {
        server.modelTool(
            name = "get_env_options",
            description = "List the plugin's environment options (name, group, type, value). Optional group filter. " +
                "Password options are listed without their value.",
            schema = toolSchema { string("group", "Only options of this group (case-insensitive)") },
        ) { args ->
            val group = args.optionalString("group")
            buildJsonObject {
                putJsonArray("options") {
                    pluginProperties(feature)
                        .filter { group == null || (it.group ?: "").equals(group, ignoreCase = true) }
                        .forEach { property ->
                            add(buildJsonObject {
                                put("name", property.name)
                                put("group", property.group ?: "")
                                put("type", property.javaClass.simpleName)
                                if (property is PasswordProperty) put("value", "***") else put("value", property.valueStringRepresentation ?: "")
                            })
                        }
                }
            }
        }

        server.modelTool(
            name = "set_env_option",
            description = "Set one of the plugin's environment options by name. Value is coerced to the option type " +
                "(boolean, number or text). Password options are refused. Changes to the MCP server's own options " +
                "apply on the next restart.",
            schema = toolSchema {
                string("name", "Option name exactly as returned by get_env_options", required = true)
                any("value", "New value (boolean, number or string depending on the option)", required = true)
            },
        ) { args ->
            val name = args.requiredString("name")
            val rawValue = args["value"] as? JsonPrimitive ?: throw McpToolException("Missing required argument 'value'.")
            val property = pluginProperties(feature).firstOrNull { it.name.equals(name, ignoreCase = true) }
                ?: throw McpToolException("No environment option named '$name'. Use get_env_options to list them.")
            property.value = coerce(property, rawValue)
            buildJsonObject {
                put("name", property.name)
                put("value", property.valueStringRepresentation ?: "")
            }
        }

        server.modelTool(
            name = "list_omf_features",
            description = "List the OMF features of the plugin with their registration state and item counts.",
        ) {
            buildJsonObject {
                putJsonArray("features") {
                    feature.plugin.features.forEach { f ->
                        add(buildJsonObject {
                            put("name", f.name)
                            put("registered", f.isRegistered)
                            put("optionCount", runCatching { f.options.size }.getOrDefault(0))
                            put("actionCount", runCatching { f.uiActions.size }.getOrDefault(0))
                        })
                    }
                }
            }
        }
    }

    private fun pluginProperties(feature: McpServerFeature): List<Property> =
        feature.plugin.environmentOptionsGroup.map { it.options.properties.toList() }.orElse(emptyList())

    private fun coerce(property: Property, value: JsonPrimitive): Any {
        val text = value.contentOrNull ?: throw McpToolException("'value' must not be null.")
        return when (property) {
            is PasswordProperty -> throw McpToolException("Password options cannot be set through MCP.")
            is BooleanProperty -> text.toBooleanStrictOrNull() ?: throw McpToolException("'${property.name}' expects true or false.")
            is NumberProperty -> {
                val number = value.doubleOrNull ?: text.toDoubleOrNull() ?: throw McpToolException("'${property.name}' expects a number.")
                when (property.value) {
                    is Int -> number.toInt()
                    is Long -> number.toLong()
                    is Float -> number.toFloat()
                    else -> number
                }
            }
            else -> text
        }
    }
}
