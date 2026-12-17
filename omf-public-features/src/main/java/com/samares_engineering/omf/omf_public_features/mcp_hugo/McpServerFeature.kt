package com.samares_engineering.omf.omf_public_features.mcp_hugo

import com.nomagic.magicdraw.properties.Property
import com.samares_engineering.omf.omf_core_framework.feature.EnvOptionsHelper
import com.samares_engineering.omf.omf_core_framework.feature.SimpleFeature
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.UIAction
import com.samares_engineering.omf.omf_core_framework.feature.registrables.hooks.base.Hook
import com.samares_engineering.omf.omf_core_framework.feature.registrables.hooks.magicdraw.AOnMagicDrawStartHook
import com.samares_engineering.omf.omf_core_framework.feature.registrables.options.option.AOptionListener
import com.samares_engineering.omf.omf_core_framework.feature.registrables.options.option.Option
import com.samares_engineering.omf.omf_public_features.mcp_hugo.actions.RestartMcpServerAction
import com.samares_engineering.omf.omf_public_features.mcp_hugo.actions.StopMcpServerAction

/**
 * MCP (Model Context Protocol) server feature: exposes the active MagicDraw project to external LLM agents over
 * Streamable HTTP on `http://127.0.0.1:<port>/mcp`. See MCP_SERVER_DESIGN.md in this package.
 *
 * Start trigger: `onRegistering()` runs before the feature's options are registered (FeatureRegisterer order), so the
 * server is started from the MagicDraw startup hook, which fires once after every feature and option exists. When the
 * feature is re-enabled at runtime (after startup), `onRegistering()` starts it directly.
 */
class McpServerFeature : SimpleFeature(NAME) {

    val runner: McpServerRunner = McpServerRunner(this)

    override fun initEnvOptionsHelper(): EnvOptionsHelper = McpOptionsHelper(this)

    override fun getEnvOptionsHelper(): McpOptionsHelper = super.getEnvOptionsHelper() as McpOptionsHelper

    override fun initOptions(): List<Option> = getEnvOptionsHelper().allOptions.onEach { option ->
        option.addListenerToRegister(object : AOptionListener() {
            override fun updateByEnvironmentProperties(list: List<Property>) {
                super.updateByEnvironmentProperties(list)
                runner.applyOptions()
            }
        })
    }

    override fun initFeatureActions(): List<UIAction> = listOf(RestartMcpServerAction(), StopMcpServerAction())

    override fun initLifeCycleHooks(): List<Hook> = listOf(StartupHook(this))

    override fun onRegistering() {
        if (runner.magicDrawStarted) runner.applyOptions()
    }

    override fun onUnregistering() {
        runner.stop()
    }

    private class StartupHook(private val feature: McpServerFeature) : AOnMagicDrawStartHook() {
        override fun onMagicDrawStart() {
            feature.runner.magicDrawStarted = true
            feature.runner.applyOptions()
        }
    }

    companion object {
        const val NAME = "MCP Server Feature"
        const val VERSION = "0.1.0"
    }
}
