package com.samares_engineering.omf.omf_public_features.mcp_hugo.actions

import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Element
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.ElementUIAction
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.annotations.MDAction
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.annotations.MenuAction
import com.samares_engineering.omf.omf_public_features.mcp_hugo.McpServerFeature

/** Re-reads the MCP env options and restarts the server (also used after changing port or token). */
@MenuAction
@MDAction(actionName = "Restart MCP Server", category = "OMF.OMF ADVANCED")
class RestartMcpServerAction : ElementUIAction() {

    override fun checkAvailability(selectedElements: List<Element>): Boolean = true

    override fun actionToPerform(selectedElements: List<Element>) {
        (feature as McpServerFeature).runner.applyOptions(forceRestart = true)
    }
}
