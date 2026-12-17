package com.samares_engineering.omf.omf_public_features.mcp_hugo.actions

import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Element
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.ElementUIAction
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.annotations.MDAction
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.annotations.MenuAction
import com.samares_engineering.omf.omf_public_features.mcp_hugo.McpServerFeature

/** Stops the MCP server until the next restart (menu action, Options dialog OK, or MagicDraw restart). */
@MenuAction
@MDAction(actionName = "Stop MCP Server", category = "OMF.OMF ADVANCED")
class StopMcpServerAction : ElementUIAction() {

    override fun checkAvailability(selectedElements: List<Element>): Boolean =
        (feature as McpServerFeature).runner.isRunning()

    override fun actionToPerform(selectedElements: List<Element>) {
        (feature as McpServerFeature).runner.stop()
    }
}
