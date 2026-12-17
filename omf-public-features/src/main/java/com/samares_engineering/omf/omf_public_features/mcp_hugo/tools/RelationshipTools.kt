package com.samares_engineering.omf.omf_public_features.mcp_hugo.tools

import com.nomagic.uml2.ext.jmi.helpers.StereotypesHelper
import com.nomagic.uml2.ext.magicdraw.classes.mddependencies.Dependency
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Classifier
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.DirectedRelationship
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Element
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Generalization
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.NamedElement
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Relationship
import com.samares_engineering.omf.omf_public_features.mcp_hugo.ElementJson
import com.samares_engineering.omf.omf_public_features.mcp_hugo.McpModel
import com.samares_engineering.omf.omf_public_features.mcp_hugo.McpToolException
import com.samares_engineering.omf.omf_public_features.mcp_hugo.modelTool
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

/** Relationships (dependencies, generalizations, SysML traceability links). */
object RelationshipTools {

    /** SysML relationship names mapped to the UML metaclass they are built on; the stereotype has the same name. */
    private val SYSML_ABSTRACTIONS = mapOf(
        "satisfy" to "Satisfy",
        "verify" to "Verify",
        "refine" to "Refine",
        "trace" to "Trace",
        "derivereqt" to "DeriveReqt",
        "derive" to "DeriveReqt",
        "copy" to "Copy",
        "allocate" to "Allocate",
    )

    fun register(server: Server) {
        server.modelTool(
            name = "get_relationships",
            description = "Relationships attached to an element: outgoing (element is the source/client), incoming " +
                "(element is the target/supplier) or all (also undirected ones such as associations). Each item " +
                "gives the relationship summary plus its source and target elements.",
            schema = toolSchema {
                string("id", "Id of the element", required = true)
                string("direction", "outgoing | incoming | all (default all)")
                integer("limit", "Maximum number of results (default 50, max 200)")
            },
        ) { args ->
            val element = McpModel.requireElement(args.requiredString("id"))
            val direction = args.optionalString("direction")?.lowercase() ?: "all"
            val limit = args.optionalInt("limit", ElementReadTools.DEFAULT_LIMIT).coerceIn(1, ElementReadTools.MAX_LIMIT)
            val relationships = linkedSetOf<Relationship>()
            when (direction) {
                "outgoing" -> relationships += element.get_directedRelationshipOfSource()
                "incoming" -> relationships += element.get_directedRelationshipOfTarget()
                "all" -> {
                    relationships += element.get_directedRelationshipOfSource()
                    relationships += element.get_directedRelationshipOfTarget()
                    relationships += element.get_relationshipOfRelatedElement()
                }
                else -> throw McpToolException("direction must be outgoing, incoming or all.")
            }
            buildJsonObject {
                putJsonArray("items") { relationships.take(limit).forEach { add(relationshipJson(it)) } }
                put("count", minOf(relationships.size, limit))
                put("truncated", relationships.size > limit)
            }
        }

        server.modelTool(
            name = "create_relationship",
            description = "Create a directed relationship from a source to a target. type: Dependency, Abstraction, " +
                "Realization, Usage, Generalization (source = specific, target = general), or SysML Satisfy, Verify, " +
                "Refine, Trace, DeriveReqt, Copy, Allocate (abstractions with the stereotype of the same name). " +
                "Dependencies are owned by the source's owner unless ownerId is given; generalizations by the source.",
            schema = toolSchema {
                string("type", "Relationship type (see description)", required = true)
                string("sourceId", "Id of the source (client / specific / satisfying element)", required = true)
                string("targetId", "Id of the target (supplier / general / requirement...)", required = true)
                string("ownerId", "Owner of the new relationship (dependencies only)")
                string("name", "Optional name")
                string("stereotype", "Extra stereotype to apply by name")
            },
            write = true,
        ) { args ->
            val type = args.requiredString("type")
            val source = McpModel.requireElement(args.requiredString("sourceId"))
            val target = McpModel.requireElement(args.requiredString("targetId"))
            if (source === target) throw McpToolException("Source and target must differ.")
            val relationship = createRelationship(type, source, target, args.optionalString("ownerId"))
            args.optionalString("name")?.let { (relationship as? NamedElement)?.name = it }
            args.optionalString("stereotype")?.let { StereotypesHelper.addStereotype(relationship, McpModel.findStereotype(it)) }
            relationshipJson(relationship)
        }
    }

    private fun createRelationship(type: String, source: Element, target: Element, ownerId: String?): Relationship {
        val key = type.lowercase()
        if (key == "generalization") {
            val specific = source as? Classifier ?: throw McpToolException("Generalization source must be a Classifier.")
            val general = target as? Classifier ?: throw McpToolException("Generalization target must be a Classifier.")
            McpModel.ensureEditable(specific, "source")
            val generalization = ElementEditTools.createByMetaclass("Generalization", null) as Generalization
            generalization.specific = specific
            generalization.general = general
            return generalization
        }
        val metaclass = when (key) {
            "dependency", "abstraction", "realization", "usage" -> key.replaceFirstChar { it.uppercase() }
            in SYSML_ABSTRACTIONS -> "Abstraction"
            else -> throw McpToolException(
                "Unknown relationship type '$type'. Use Dependency, Abstraction, Realization, Usage, Generalization, " +
                    "Satisfy, Verify, Refine, Trace, DeriveReqt, Copy or Allocate."
            )
        }
        val owner = ownerId?.let(McpModel::requireElement)
            ?: source.owner
            ?: throw McpToolException("The source has no owner; pass ownerId.")
        McpModel.ensureEditable(owner, "owner")
        val dependency = ElementEditTools.createByMetaclass(metaclass, owner) as Dependency
        dependency.client.add(source as? NamedElement ?: throw McpToolException("Dependency source must be a NamedElement."))
        dependency.supplier.add(target as? NamedElement ?: throw McpToolException("Dependency target must be a NamedElement."))
        SYSML_ABSTRACTIONS[key]?.let { StereotypesHelper.addStereotype(dependency, McpModel.findStereotype(it, "SysML")) }
        return dependency
    }

    fun relationshipJson(relationship: Relationship): JsonObject = buildJsonObject {
        ElementJson.summary(relationship).forEach { (k, v) -> put(k, v) }
        val (sources, targets) = when (relationship) {
            is DirectedRelationship -> relationship.source.toList() to relationship.target.toList()
            else -> relationship.relatedElement.toList() to emptyList()
        }
        putJsonArray("source") { sources.forEach { add(endJson(it)) } }
        putJsonArray("target") { targets.forEach { add(endJson(it)) } }
    }

    private fun endJson(element: Element): JsonObject = buildJsonObject {
        put("id", element.id)
        put("name", ElementJson.nameOf(element))
        put("metaclass", element.classType.simpleName)
    }
}
