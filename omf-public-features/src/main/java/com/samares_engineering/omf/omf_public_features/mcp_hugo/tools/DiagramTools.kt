package com.samares_engineering.omf.omf_public_features.mcp_hugo.tools

import com.nomagic.magicdraw.core.Application
import com.nomagic.magicdraw.export.image.ImageExporter
import com.nomagic.magicdraw.openapi.uml.ModelElementsManager
import com.nomagic.magicdraw.openapi.uml.PresentationElementsManager
import com.nomagic.magicdraw.uml.symbols.DiagramPresentationElement
import com.nomagic.magicdraw.uml.symbols.PresentationElement
import com.nomagic.magicdraw.uml.symbols.paths.PathElement
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Diagram
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.DirectedRelationship
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Element
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Namespace
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Relationship
import com.samares_engineering.omf.omf_core_framework.utils.utils.diagrams.LayoutManager
import com.samares_engineering.omf.omf_public_features.mcp_hugo.ElementJson
import com.samares_engineering.omf.omf_public_features.mcp_hugo.McpImage
import com.samares_engineering.omf.omf_public_features.mcp_hugo.McpModel
import com.samares_engineering.omf.omf_public_features.mcp_hugo.McpToolException
import com.samares_engineering.omf.omf_public_features.mcp_hugo.imageTool
import com.samares_engineering.omf.omf_public_features.mcp_hugo.modelTool
import com.samares_engineering.omf.omf_public_features.mcp_hugo.optionalBoolean
import com.samares_engineering.omf.omf_public_features.mcp_hugo.optionalInt
import com.samares_engineering.omf.omf_public_features.mcp_hugo.optionalString
import com.samares_engineering.omf.omf_public_features.mcp_hugo.requiredString
import com.samares_engineering.omf.omf_public_features.mcp_hugo.requiredStringList
import com.samares_engineering.omf.omf_public_features.mcp_hugo.toolSchema
import io.modelcontextprotocol.kotlin.sdk.server.Server
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO

/** Diagrams: list, inspect, open, create, populate, export as image. */
object DiagramTools {
    const val DEFAULT_MAX_WIDTH = 1600
    const val MAX_WIDTH = 4000

    private val COMMON_TYPES = listOf(
        "SysML Block Definition Diagram", "SysML Internal Block Diagram", "SysML Package Diagram",
        "SysML Requirement Diagram", "SysML Parametric Diagram", "SysML Activity Diagram",
        "SysML State Machine Diagram", "SysML Sequence Diagram", "SysML Use Case Diagram",
        "Class Diagram", "Package Diagram", "Activity Diagram", "State Machine Diagram",
    )

    fun register(server: Server) {
        server.modelTool(
            name = "list_diagrams",
            description = "Diagrams of the active project, optionally restricted to those owned (directly or " +
                "indirectly) by scopeId and/or of a given type (e.g. 'SysML Block Definition Diagram').",
            schema = toolSchema {
                string("scopeId", "Only diagrams under this element")
                string("type", "Diagram type name, case-insensitive substring (e.g. 'Internal Block')")
                integer("limit", "Maximum number of results (default 50, max 200)")
            },
        ) { args ->
            val project = McpModel.requireProject()
            val scope = args.optionalString("scopeId")?.let(McpModel::requireElement)
            val type = args.optionalString("type")?.lowercase()
            val limit = args.optionalInt("limit", ElementReadTools.DEFAULT_LIMIT).coerceIn(1, ElementReadTools.MAX_LIMIT)
            val matches = project.diagrams
                .filter { scope == null || isUnder(it.diagram, scope) }
                .filter { type == null || it.diagramType.type.lowercase().contains(type) }
                .sortedBy { it.diagram.name ?: "" }
            buildJsonObject {
                putJsonArray("items") { matches.take(limit).forEach { add(diagramJson(it)) } }
                put("count", minOf(matches.size, limit))
                put("truncated", matches.size > limit)
            }
        }

        server.modelTool(
            name = "get_diagram",
            description = "Details of a diagram and the elements it displays (top-level symbols; nested symbols " +
                "such as ports and parts inside a block are included with their parent id).",
            schema = toolSchema {
                string("id", "Id of the diagram element", required = true)
                integer("limit", "Maximum number of symbols to return (default 200, max 1000)")
            },
        ) { args ->
            val diagram = requireDiagram(args.requiredString("id"))
            val limit = args.optionalInt("limit", 200).coerceIn(1, 1000)
            diagram.ensureLoaded()
            val symbols = mutableListOf<JsonObject>()
            collectSymbols(diagram.presentationElements, null, symbols)
            buildJsonObject {
                diagramJson(diagram).forEach { (k, v) -> put(k, v) }
                putJsonArray("symbols") { symbols.take(limit).forEach { add(it) } }
                put("symbolCount", symbols.size)
                put("truncated", symbols.size > limit)
            }
        }

        server.modelTool(
            name = "open_diagram",
            description = "Open a diagram in the MagicDraw UI and make it the active diagram.",
            schema = toolSchema { string("id", "Id of the diagram element", required = true) },
        ) { args ->
            val diagram = requireDiagram(args.requiredString("id"))
            diagram.open()
            buildJsonObject {
                put("opened", true)
                put("id", diagram.diagram.id)
            }
        }

        server.modelTool(
            name = "create_diagram",
            description = "Create an empty diagram of the given type under an owner (a package, block...). Types are " +
                "MagicDraw diagram type names such as ${COMMON_TYPES.take(4).joinToString { "'$it'" }}...",
            schema = toolSchema {
                string("type", "Diagram type name (see description)", required = true)
                string("ownerId", "Id of the owner namespace", required = true)
                string("name", "Diagram name")
            },
            write = true,
        ) { args ->
            val type = resolveDiagramType(args.requiredString("type"))
            val owner = McpModel.requireElement(args.requiredString("ownerId")) as? Namespace
                ?: throw McpToolException("The owner of a diagram must be a Namespace (package, block, activity...).")
            McpModel.ensureEditable(owner, "owner")
            val diagram = ModelElementsManager.getInstance().createDiagram(type, owner)
            args.optionalString("name")?.let { diagram.name = it }
            diagramJson(McpModel.requireProject().getDiagram(diagram) ?: throw McpToolException("Diagram created but not found."))
        }

        server.modelTool(
            name = "add_to_diagram",
            description = "Display elements on a diagram: a shape for each element (skipped when already displayed), " +
                "a path for each relationship whose two ends are displayed. Optionally runs a quick layout.",
            schema = toolSchema {
                string("diagramId", "Id of the diagram element", required = true)
                stringArray("elementIds", "Ids of the elements and/or relationships to display", required = true)
                boolean("layout", "Apply MagicDraw's quick layout afterwards (default false)")
            },
            write = true,
        ) { args ->
            val diagram = requireDiagram(args.requiredString("diagramId"))
            McpModel.ensureEditable(diagram.diagram, "diagram")
            diagram.ensureLoaded()
            val manager = PresentationElementsManager.getInstance()
            val added = mutableListOf<String>()
            val skipped = mutableListOf<JsonObject>()
            val elements = args.requiredStringList("elementIds").map(McpModel::requireElement)
            // shapes first so that paths can find their ends
            elements.filter { it !is Relationship }.forEach { element ->
                if (diagram.findPresentationElement(element, null) != null) {
                    skipped += skip(element, "already displayed")
                } else {
                    manager.createShapeElement(element, diagram)
                    added += element.id
                }
            }
            elements.filterIsInstance<Relationship>().forEach { relationship ->
                val (source, target) = relationshipEnds(relationship)
                val sourcePe = source?.let { diagram.findPresentationElement(it, null) }
                val targetPe = target?.let { diagram.findPresentationElement(it, null) }
                when {
                    diagram.findPresentationElement(relationship, null) != null -> skipped += skip(relationship, "already displayed")
                    sourcePe == null || targetPe == null -> skipped += skip(relationship, "source or target is not displayed on the diagram")
                    else -> {
                        manager.createPathElement(relationship, sourcePe, targetPe)
                        added += relationship.id
                    }
                }
            }
            if (args.optionalBoolean("layout", false)) LayoutManager(diagram).applyQuickLayout()
            buildJsonObject {
                put("diagramId", diagram.diagram.id)
                putJsonArray("added") { added.forEach { add(it) } }
                putJsonArray("skipped") { skipped.forEach { add(it) } }
            }
        }

        server.imageTool(
            name = "export_diagram_image",
            description = "Render a diagram as a PNG image (downscaled to maxWidth pixels wide, default 1600) " +
                "and return it as image content plus its dimensions.",
            schema = toolSchema {
                string("id", "Id of the diagram element", required = true)
                integer("maxWidth", "Maximum image width in pixels (default 1600, max 4000)")
            },
        ) { args ->
            val diagram = requireDiagram(args.requiredString("id"))
            val maxWidth = args.optionalInt("maxWidth", DEFAULT_MAX_WIDTH).coerceIn(100, MAX_WIDTH)
            diagram.ensureLoaded()
            val file = File.createTempFile("omf-mcp-diagram", ".png")
            val original = try {
                ImageExporter.export(diagram, ImageExporter.PNG, file)
                ImageIO.read(file) ?: throw McpToolException("MagicDraw produced an empty image for this diagram.")
            } finally {
                file.delete()
            }
            val image = downscale(original, maxWidth)
            val bytes = ByteArrayOutputStream().also { ImageIO.write(image, "png", it) }.toByteArray()
            McpImage(
                bytes = bytes,
                mimeType = "image/png",
                info = buildJsonObject {
                    put("id", diagram.diagram.id)
                    put("name", diagram.diagram.name ?: "")
                    put("width", image.width)
                    put("height", image.height)
                    put("originalWidth", original.width)
                    put("originalHeight", original.height)
                },
            )
        }
    }

    private fun requireDiagram(id: String): DiagramPresentationElement {
        val element = McpModel.requireElement(id)
        val diagram = element as? Diagram
            ?: throw McpToolException("Element $id is a ${element.classType.simpleName}, not a Diagram. Use list_diagrams.")
        return McpModel.requireProject().getDiagram(diagram)
            ?: throw McpToolException("Diagram $id has no presentation element (not loaded?).")
    }

    private fun resolveDiagramType(requested: String): String {
        val application = Application.getInstance()
        if (application.getDiagramDescriptor(requested) != null) return requested
        val match = COMMON_TYPES.firstOrNull { it.equals(requested, ignoreCase = true) }
            ?.takeIf { application.getDiagramDescriptor(it) != null }
        return match ?: throw McpToolException(
            "Unknown diagram type '$requested'. Known types include: ${COMMON_TYPES.joinToString()}."
        )
    }

    private fun isUnder(diagram: Diagram, scope: Element): Boolean {
        var owner: Element? = diagram.owner
        while (owner != null) {
            if (owner === scope) return true
            owner = owner.owner
        }
        return false
    }

    private fun relationshipEnds(relationship: Relationship): Pair<Element?, Element?> = when (relationship) {
        is DirectedRelationship -> relationship.source.firstOrNull() to relationship.target.firstOrNull()
        else -> relationship.relatedElement.let { it.firstOrNull() to it.drop(1).firstOrNull() }
    }

    private fun collectSymbols(symbols: List<PresentationElement>, parentId: String?, out: MutableList<JsonObject>) {
        symbols.forEach { symbol ->
            val element = symbol.element ?: return@forEach
            out += buildJsonObject {
                put("elementId", element.id)
                put("name", ElementJson.nameOf(element))
                put("metaclass", element.classType.simpleName)
                put("kind", if (symbol is PathElement) "path" else "shape")
                if (parentId != null) put("parentElementId", parentId)
            }
            collectSymbols(symbol.presentationElements, element.id, out)
        }
    }

    private fun skip(element: Element, reason: String): JsonObject = buildJsonObject {
        put("id", element.id)
        put("reason", reason)
    }

    fun diagramJson(diagram: DiagramPresentationElement): JsonObject = buildJsonObject {
        ElementJson.summary(diagram.diagram).forEach { (k, v) -> put(k, v) }
        put("diagramType", diagram.diagramType.type)
        put("contextId", diagram.diagram.context?.id ?: "")
        put("isLoaded", diagram.isLoaded)
    }

    private fun downscale(image: BufferedImage, maxWidth: Int): BufferedImage {
        if (image.width <= maxWidth) return image
        val scale = maxWidth.toDouble() / image.width
        val height = (image.height * scale).toInt().coerceAtLeast(1)
        val scaled = BufferedImage(maxWidth, height, BufferedImage.TYPE_INT_ARGB)
        val graphics = scaled.createGraphics()
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        graphics.drawImage(image, 0, 0, maxWidth, height, null)
        graphics.dispose()
        return scaled
    }
}
