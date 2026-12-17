package com.samares_engineering.omf.omf_public_features.mcp_hugo.tools

import com.nomagic.uml2.ext.jmi.helpers.StereotypesHelper
import com.nomagic.uml2.ext.jmi.helpers.TagsHelper
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Element
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Enumeration
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.EnumerationLiteral
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Property
import com.nomagic.uml2.ext.magicdraw.mdprofiles.Stereotype
import com.samares_engineering.omf.omf_public_features.mcp_hugo.ElementJson
import com.samares_engineering.omf.omf_public_features.mcp_hugo.McpModel
import com.samares_engineering.omf.omf_public_features.mcp_hugo.McpToolException
import com.samares_engineering.omf.omf_public_features.mcp_hugo.modelTool
import com.samares_engineering.omf.omf_public_features.mcp_hugo.optionalInt
import com.samares_engineering.omf.omf_public_features.mcp_hugo.optionalString
import com.samares_engineering.omf.omf_public_features.mcp_hugo.requiredString
import com.samares_engineering.omf.omf_public_features.mcp_hugo.toolSchema
import io.modelcontextprotocol.kotlin.sdk.server.Server
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** Profiles, stereotypes and tagged values. */
object StereotypeTools {

    fun register(server: Server) {
        server.modelTool(
            name = "list_profiles",
            description = "Profiles used by the active project (SysML, MagicDraw, custom...) with their stereotype count.",
        ) {
            val project = McpModel.requireProject()
            val byProfile = StereotypesHelper.getAllStereotypes(project).groupBy { it.profile }
            buildJsonObject {
                putJsonArray("items") {
                    StereotypesHelper.getAllProfiles(project).forEach { profile ->
                        add(buildJsonObject {
                            put("id", profile.id)
                            put("name", profile.name ?: "")
                            put("stereotypeCount", byProfile[profile]?.size ?: 0)
                        })
                    }
                }
            }
        }

        server.modelTool(
            name = "list_stereotypes",
            description = "Stereotypes available in the project, with the metaclasses they extend and their tag " +
                "definitions. Filter by profile name and/or name substring; results are capped by limit.",
            schema = toolSchema {
                string("profile", "Only stereotypes of this profile (e.g. SysML)")
                string("name", "Substring of the stereotype name, case-insensitive")
                integer("limit", "Maximum number of results (default 50, max 200)")
            },
        ) { args ->
            val profile = args.optionalString("profile")
            val name = args.optionalString("name")?.lowercase()
            val limit = args.optionalInt("limit", ElementReadTools.DEFAULT_LIMIT).coerceIn(1, ElementReadTools.MAX_LIMIT)
            val matches = StereotypesHelper.getAllStereotypes(McpModel.requireProject())
                .filter { profile == null || it.profile?.name.equals(profile, ignoreCase = true) }
                .filter { name == null || (it.name ?: "").lowercase().contains(name) }
                .sortedBy { it.name ?: "" }
            buildJsonObject {
                putJsonArray("items") { matches.take(limit).forEach { add(stereotypeJson(it)) } }
                put("count", minOf(matches.size, limit))
                put("truncated", matches.size > limit)
            }
        }

        server.modelTool(
            name = "apply_stereotype",
            description = "Apply a stereotype (by name) to an element. The stereotype must extend the element's metaclass.",
            schema = toolSchema {
                string("id", "Id of the element", required = true)
                string("stereotype", "Stereotype name, e.g. Block, Requirement", required = true)
                string("profile", "Profile name, to disambiguate stereotypes with the same name")
            },
            write = true,
        ) { args ->
            val element = McpModel.requireElement(args.requiredString("id"))
            McpModel.ensureEditable(element)
            val stereotype = McpModel.findStereotype(args.requiredString("stereotype"), args.optionalString("profile"))
            if (!StereotypesHelper.canApplyStereotype(element, stereotype)) {
                throw McpToolException(
                    "Stereotype '${stereotype.name}' cannot be applied to a ${element.classType.simpleName}; it extends " +
                        StereotypesHelper.getBaseClasses(stereotype).map { it.name } + "."
                )
            }
            StereotypesHelper.addStereotype(element, stereotype)
            ElementJson.summary(element)
        }

        server.modelTool(
            name = "remove_stereotype",
            description = "Remove an applied stereotype (by name) from an element; its tagged values are lost.",
            schema = toolSchema {
                string("id", "Id of the element", required = true)
                string("stereotype", "Name of the applied stereotype to remove", required = true)
            },
            write = true,
        ) { args ->
            val element = McpModel.requireElement(args.requiredString("id"))
            McpModel.ensureEditable(element)
            val stereotype = appliedStereotype(element, args.requiredString("stereotype"))
            StereotypesHelper.removeStereotype(element, stereotype)
            ElementJson.summary(element)
        }

        server.modelTool(
            name = "get_tag_values",
            description = "Tagged values of an element, grouped by applied stereotype: each tag with its type, " +
                "multiplicity and current values (elements are returned as {id, name}).",
            schema = toolSchema {
                string("id", "Id of the element", required = true)
                string("stereotype", "Only this applied stereotype (default: all applied stereotypes)")
            },
        ) { args ->
            val element = McpModel.requireElement(args.requiredString("id"))
            val stereotypes = args.optionalString("stereotype")?.let { listOf(appliedStereotype(element, it)) }
                ?: element.appliedStereotype
            buildJsonObject {
                put("id", element.id)
                putJsonArray("stereotypes") {
                    stereotypes.forEach { stereotype ->
                        add(buildJsonObject {
                            put("stereotype", stereotype.name ?: "")
                            put("profile", stereotype.profile?.name ?: "")
                            putJsonArray("tags") {
                                tagDefinitions(stereotype).forEach { tag ->
                                    add(buildJsonObject {
                                        putTagDefinition(tag)
                                        val values = runCatching { TagsHelper.getStereotypePropertyValue(element, stereotype, tag.name) }
                                            .getOrDefault(emptyList<Any?>())
                                        putJsonArray("values") { values.forEach { add(valueJson(it)) } }
                                    })
                                }
                            }
                        })
                    }
                }
            }
        }

        server.modelTool(
            name = "set_tag_value",
            description = "Set a tagged value of an applied stereotype. value: string, number or boolean for " +
                "primitive tags, an enumeration literal name for enumeration tags, an element id for element-typed " +
                "tags; an array for multi-valued tags; null clears the tag.",
            schema = toolSchema {
                string("id", "Id of the element", required = true)
                string("stereotype", "Name of the applied stereotype owning the tag", required = true)
                string("tag", "Tag (stereotype property) name", required = true)
                any("value", "New value (see description)", required = true)
            },
            write = true,
        ) { args ->
            val element = McpModel.requireElement(args.requiredString("id"))
            McpModel.ensureEditable(element)
            val stereotype = appliedStereotype(element, args.requiredString("stereotype"))
            val tagName = args.requiredString("tag")
            val tag = tagDefinitions(stereotype).firstOrNull { it.name.equals(tagName, ignoreCase = true) }
                ?: throw McpToolException(
                    "Stereotype '${stereotype.name}' has no tag '$tagName'. Tags: ${tagDefinitions(stereotype).map { it.name }}"
                )
            val value = coerceTagValue(tag, args["value"] ?: JsonNull)
            TagsHelper.setStereotypePropertyValue(element, stereotype, tag.name, value)
            val values = TagsHelper.getStereotypePropertyValue(element, stereotype, tag.name)
            buildJsonObject {
                put("id", element.id)
                put("stereotype", stereotype.name ?: "")
                put("tag", tag.name ?: "")
                putJsonArray("values") { values.forEach { add(valueJson(it)) } }
            }
        }
    }

    private fun appliedStereotype(element: Element, name: String): Stereotype =
        element.appliedStereotype.firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?: throw McpToolException(
                "Stereotype '$name' is not applied to ${element.id}; applied: ${element.appliedStereotype.map { it.name }}"
            )

    /** Own and inherited tag definitions of a stereotype (stereotype generalizations are walked). */
    fun tagDefinitions(stereotype: Stereotype): List<Property> {
        val seen = linkedSetOf<Stereotype>()
        val queue = ArrayDeque(listOf(stereotype))
        val tags = linkedMapOf<String, Property>()
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            if (!seen.add(current)) continue
            current.ownedAttribute.forEach { property ->
                val name = property.name ?: return@forEach
                if (name.startsWith("base_")) return@forEach
                tags.putIfAbsent(name, property)
            }
            current.generalization.mapNotNull { it.general as? Stereotype }.forEach(queue::addLast)
        }
        return tags.values.toList()
    }

    private fun stereotypeJson(stereotype: Stereotype): JsonObject = buildJsonObject {
        put("id", stereotype.id)
        put("name", stereotype.name ?: "")
        put("profile", stereotype.profile?.name ?: "")
        put("isAbstract", stereotype.isAbstract)
        putJsonArray("metaclasses") { StereotypesHelper.getBaseClasses(stereotype).forEach { add(it.name ?: "") } }
        putJsonArray("tags") { tagDefinitions(stereotype).forEach { add(buildJsonObject { putTagDefinition(it) }) } }
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.putTagDefinition(tag: Property) {
        put("name", tag.name ?: "")
        put("type", tag.type?.name ?: "")
        put("isMultiple", tag.upper != 1)
    }

    private fun valueJson(value: Any?): JsonElement = when (value) {
        null -> JsonNull
        is Element -> buildJsonObject {
            put("id", value.id)
            put("name", ElementJson.nameOf(value))
        }
        is Boolean -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value)
        is Collection<*> -> buildJsonArray { value.forEach { add(valueJson(it)) } }
        else -> JsonPrimitive(value.toString())
    }

    /** Converts the JSON argument into what MagicDraw expects for the tag's type (list for multi-valued tags). */
    private fun coerceTagValue(tag: Property, json: JsonElement): Any? {
        if (json is JsonNull) return null
        val items = if (json is JsonArray) json.toList() else listOf(json)
        val converted = items.map { coerceSingle(tag, it) }
        return if (tag.upper != 1) converted else converted.single()
    }

    private fun coerceSingle(tag: Property, json: JsonElement): Any {
        val primitive = json as? JsonPrimitive
            ?: throw McpToolException("Tag '${tag.name}' values must be primitives (string, number, boolean), got $json.")
        val type = tag.type
        val typeName = type?.name ?: ""
        return when {
            type is Enumeration -> (type as Enumeration).ownedLiteral
                .firstOrNull { it.name.equals(primitive.contentOrNull, ignoreCase = true) }
                ?: throw McpToolException("'$primitive' is not a literal of ${type.name}: ${type.ownedLiteral.map(EnumerationLiteral::getName)}")
            typeName == "Boolean" -> primitive.booleanOrNull ?: primitive.content.toBooleanStrictOrNull()
                ?: throw McpToolException("Tag '${tag.name}' expects a boolean.")
            typeName == "Integer" || typeName == "UnlimitedNatural" -> primitive.intOrNull
                ?: throw McpToolException("Tag '${tag.name}' expects an integer.")
            typeName == "Real" -> primitive.doubleOrNull ?: throw McpToolException("Tag '${tag.name}' expects a number.")
            typeName == "String" || type == null -> primitive.content
            else -> McpModel.requireProject().getElementByID(primitive.content) as? Element
                ?: throw McpToolException("Tag '${tag.name}' is typed by $typeName: pass the id of an element.")
        }
    }
}
