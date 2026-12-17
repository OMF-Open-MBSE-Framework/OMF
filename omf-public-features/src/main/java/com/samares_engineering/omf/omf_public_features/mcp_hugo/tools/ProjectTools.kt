package com.samares_engineering.omf.omf_public_features.mcp_hugo.tools

import com.nomagic.magicdraw.core.Application
import com.nomagic.magicdraw.core.project.ProjectDescriptorsFactory
import com.samares_engineering.omf.omf_core_framework.utils.OMFUtils
import com.samares_engineering.omf.omf_public_features.mcp_hugo.ElementJson
import com.samares_engineering.omf.omf_public_features.mcp_hugo.McpModel
import com.samares_engineering.omf.omf_public_features.mcp_hugo.McpServerFeature
import com.samares_engineering.omf.omf_public_features.mcp_hugo.McpToolException
import com.samares_engineering.omf.omf_public_features.mcp_hugo.modelTool
import com.samares_engineering.omf.omf_public_features.mcp_hugo.requiredString
import com.samares_engineering.omf.omf_public_features.mcp_hugo.toolSchema
import io.modelcontextprotocol.kotlin.sdk.server.Server
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.io.File

/** Tools about the MagicDraw instance and the active project. */
object ProjectTools {

    fun register(server: Server, feature: McpServerFeature) {
        server.modelTool(
            name = "get_status",
            description = "Status of the MagicDraw instance: version, whether a project is open, the active project " +
                "(name, rootId of its model) and the list of open projects. Call this first.",
        ) {
            val project = OMFUtils.getProject()
            buildJsonObject {
                put("magicDrawOpenApiVersion", Application.getInstance().openAPIVersion ?: "")
                put("mcpServerVersion", McpServerFeature.VERSION)
                put("serverUrl", feature.runner.url())
                put("projectOpen", project != null)
                if (project != null) {
                    put("projectName", project.name)
                    put("rootId", project.primaryModel.id)
                    put("isRemote", project.isRemote)
                    put("isDirty", project.isDirty)
                    put("fileName", project.fileName ?: "")
                }
                putJsonArray("openProjects") {
                    Application.getInstance().projectsManager.projects.forEach { p ->
                        add(buildJsonObject {
                            put("name", p.name)
                            put("active", p === project)
                        })
                    }
                }
            }
        }

        server.modelTool(
            name = "open_project",
            description = "Open a local MagicDraw project file (.mdzip/.mdxml) by absolute path and make it the " +
                "active project. Teamwork Cloud projects are not supported by this tool.",
            schema = toolSchema { string("path", "Absolute path of the .mdzip/.mdxml file", required = true) },
        ) { args ->
            val file = File(args.requiredString("path"))
            if (!file.isFile) throw McpToolException("File not found: ${file.absolutePath}")
            val descriptor = ProjectDescriptorsFactory.createProjectDescriptor(file.toURI())
                ?: throw McpToolException("MagicDraw could not create a project descriptor for ${file.absolutePath}")
            Application.getInstance().projectsManager.loadProject(descriptor, true)
            val project = McpModel.requireProject()
            buildJsonObject {
                put("projectName", project.name)
                put("rootId", project.primaryModel.id)
            }
        }

        server.modelTool(
            name = "close_project",
            description = "Close the active project without saving. Unsaved changes are lost: confirm with the user first.",
        ) {
            val project = McpModel.requireProject()
            val name = project.name
            Application.getInstance().projectsManager.closeProjectNoSave()
            buildJsonObject {
                put("closed", true)
                put("projectName", name)
            }
        }

        server.modelTool(
            name = "get_root",
            description = "Summary of the root model element (primary model) of the active project. " +
                "Use its id with get_children to start browsing.",
        ) {
            ElementJson.summary(McpModel.requireProject().primaryModel)
        }
    }
}
