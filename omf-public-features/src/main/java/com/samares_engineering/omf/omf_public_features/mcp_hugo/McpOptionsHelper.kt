package com.samares_engineering.omf.omf_public_features.mcp_hugo

import com.nomagic.magicdraw.properties.BooleanProperty
import com.nomagic.magicdraw.properties.NumberProperty
import com.nomagic.magicdraw.properties.PasswordProperty
import com.samares_engineering.omf.omf_core_framework.errors.exceptions.core.FeatureRegisteringException
import com.samares_engineering.omf.omf_core_framework.feature.EnvOptionsHelper
import com.samares_engineering.omf.omf_core_framework.feature.OMFFeature
import com.samares_engineering.omf.omf_core_framework.feature.registrables.options.option.OptionImpl
import com.samares_engineering.omf.omf_core_framework.feature.registrables.options.option.OptionKind

/**
 * Environment options of the MCP server (Options > Environment > plugin group > "MCP Server").
 * The property id strings double as the labels shown in the options dialog.
 */
class McpOptionsHelper(feature: OMFFeature) : EnvOptionsHelper(feature) {

    private val group
        get() = getFeature().plugin.environmentOptionsGroup
            .orElseThrow { FeatureRegisteringException("Environment options group not registered for plugin") }

    val allOptions: List<OptionImpl>
        get() {
            val g = group
            return listOf(
                OptionImpl(BooleanProperty(ENABLED, true), GROUP, g, OptionKind.Environment),
                OptionImpl(NumberProperty(PORT, DEFAULT_PORT, 1024.0, 65535.0), GROUP, g, OptionKind.Environment),
                OptionImpl(PasswordProperty(TOKEN, ""), GROUP, g, OptionKind.Environment),
            )
        }

    val enabled: Boolean
        get() = getPropertyByName(ENABLED)?.value as? Boolean ?: true

    val port: Int
        get() = (getPropertyByName(PORT)?.value as? Number)?.toInt() ?: DEFAULT_PORT

    /** Empty means no authentication: the server is then only protected by its 127.0.0.1 bind. */
    val token: String
        get() = getPropertyByName(TOKEN)?.value as? String ?: ""

    companion object {
        const val GROUP = "MCP Server"
        const val ENABLED = "MCP server enabled"
        const val PORT = "MCP server port"
        const val TOKEN = "MCP server bearer token (empty = no authentication, local access only)"
        const val DEFAULT_PORT = 9852
    }
}
