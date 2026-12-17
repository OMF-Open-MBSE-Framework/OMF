package com.samares_engineering.omf.omf_public_features.mcp_hugo.tools

import com.nomagic.magicdraw.core.Application
import com.nomagic.magicdraw.core.project.ProjectDescriptorsFactory
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Element
import com.samares_engineering.omf.omf_core_framework.utils.OMFUtils
import com.samares_engineering.omf.omf_public_features.mcp_hugo.ElementJson
import com.samares_engineering.omf.omf_public_features.mcp_hugo.McpModel
import com.samares_engineering.omf.omf_public_features.mcp_hugo.McpToolException
import com.samares_engineering.omf.omf_public_features.mcp_hugo.modelTool
import com.samares_engineering.omf.omf_public_features.mcp_hugo.requiredString
import com.samares_engineering.omf.omf_public_features.mcp_hugo.toolSchema
import io.modelcontextprotocol.kotlin.sdk.server.Server
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Tools acting on the MagicDraw workbench: saving, switching projects, selection, specification dialog. */
object WorkbenchTools {

    fun register(server: Server) {
        server.modelTool(
            name = "save_project",
            description = "Save the active local project to its file. Teamwork Cloud projects are not supported " +
                "(they need a commit). Confirm with the user before saving.",
        ) {
            val project = McpModel.requireProject()
            if (project.isRemote) throw McpToolException("The active project is a Teamwork Cloud project; saving requires a commit, which is not supported yet.")
            if (project.fileName.isNullOrEmpty()) throw McpToolException("The project has never been saved; save it once from MagicDraw to choose a file.")
            val descriptor = ProjectDescriptorsFactory.getDescriptorForProject(project)
                ?: throw McpToolException("MagicDraw could not build a descriptor for the project.")
            val saved = Application.getInstance().projectsManager.saveProject(descriptor, true)
            if (!saved) throw McpToolException("MagicDraw reported that the save failed; check the MagicDraw log.")
            buildJsonObject {
                put("saved", true)
                put("fileName", project.fileName ?: "")
            }
        }

        server.modelTool(
            name = "switch_active_project",
            description = "Make another open project the active one (names come from get_status.openProjects).",
            schema = toolSchema { string("name", "Name of the open project to activate", required = true) },
        ) { args ->
            val name = args.requiredString("name")
            val manager = Application.getInstance().projectsManager
            val project = manager.projects.firstOrNull { it.name == name }
                ?: throw McpToolException("No open project named '$name'. Open projects: ${manager.projects.map { it.name }}")
            manager.setActiveProject(project)
            buildJsonObject {
                put("projectName", project.name)
                put("rootId", project.primaryModel.id)
            }
        }

        server.modelTool(
            name = "get_selection",
            description = "What the user currently has selected: elements in the containment tree and symbols in " +
                "the active diagram. Useful to act on 'this element' without asking for ids.",
        ) {
            val project = McpModel.requireProject()
            val browserSelection = runCatching {
                project.browser?.containmentTree?.selectedNodes.orEmpty()
                    .mapNotNull { it.userObject as? Element }
            }.getOrDefault(emptyList())
            val activeDiagram = project.activeDiagram
            buildJsonObject {
                putJsonArray("containmentTree") { browserSelection.forEach { add(ElementJson.summary(it)) } }
                if (activeDiagram != null) {
                    putJsonObject("activeDiagram") {
                        put("id", activeDiagram.diagram.id)
                        put("name", activeDiagram.diagram.name ?: "")
                        putJsonArray("selected") {
                            activeDiagram.selected.mapNotNull { it.element }.distinct().forEach { add(ElementJson.summary(it)) }
                        }
                    }
                }
            }
        }

        server.modelTool(
            name = "select_in_tree",
            description = "Select and reveal an element in the MagicDraw containment tree.",
            schema = toolSchema { string("id", "Id of the element", required = true) },
        ) { args ->
            val element = McpModel.requireElement(args.requiredString("id"))
            OMFUtils.selectElementInContainmentTree(element)
            buildJsonObject { put("selected", element.id) }
        }

        server.modelTool(
            name = "open_specification",
            description = "Open the MagicDraw specification dialog of an element for the user.",
            schema = toolSchema { string("id", "Id of the element", required = true) },
        ) { args ->
            val element = McpModel.requireElement(args.requiredString("id"))
            OMFUtils.openSpecification(element)
            buildJsonObject { put("opened", element.id) }
        }
    }
}
