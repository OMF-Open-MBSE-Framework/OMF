/*******************************************************************************
 * @copyright Copyright (c) 2022-2026 Samares-Engineering
 * @Licence: EPL 2.0
 ******************************************************************************/

package com.samares_engineering.omf.omf_core_framework.feature.mcp

import com.samares_engineering.omf.omf_core_framework.feature.AFeature
import com.samares_engineering.omf.omf_core_framework.feature.EnvOptionsHelper
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.UIAction
import com.samares_engineering.omf.omf_core_framework.feature.registrables.hooks.base.Hook
import com.samares_engineering.omf.omf_core_framework.feature.registrables.liveactions.liveaction_engine.CharacterizedEvent
import com.samares_engineering.omf.omf_core_framework.feature.registrables.liveactions.liveaction_engine.LiveActionEngine
import com.samares_engineering.omf.omf_core_framework.feature.registrables.options.option.Option

/**
 * Base type for OMF features exposed to MCP-style callers.
 * Capabilities are discovered at runtime (factories, layout, plugin actions); nothing is registered per tool here.
 */
abstract class MCPFeature(name: String) : AFeature(name) {

    private val toolInvoker = MCPToolInvoker(this)

    /** Lists callable names for a category. The catalog is rebuilt on each call. */
    fun list(category: String): List<String> = toolInvoker.list(category)

    /**
     * Invokes a discovered capability. Factory names use `FactorySimpleName.methodName`
     * (e.g. `SysMLFactory.createBlock`).
     */
    fun call(category: String, name: String, vararg args: Any?): Any? =
        toolInvoker.call(category, name, args)

    override fun initFeatureActions(): List<UIAction> = emptyList()

    override fun initLiveActions(): List<LiveActionEngine<CharacterizedEvent>> = emptyList()

    override fun initProjectOnlyLiveActions(): List<LiveActionEngine<CharacterizedEvent>> = emptyList()

    override fun initOptions(): List<Option> = emptyList()

    override fun initProjectOnlyOptions(): List<Option> = emptyList()

    override fun initLifeCycleHooks(): List<Hook> = emptyList()

    override fun initEnvOptionsHelper(): EnvOptionsHelper? = null

    companion object {
        const val CATEGORY_FACTORY = "factory"
        const val CATEGORY_LAYOUT = "layout"
        const val CATEGORY_ACTION = "action"
        const val CATEGORY_UNDO = "undo"
        const val CATEGORY_REDO = "redo"
        const val CATEGORY_SIMULATION = "simulation"
        const val CATEGORY_COLOR = "color"
        const val CATEGORY_PROJECT = "project"
        const val CATEGORY_MODEL = "model"
        const val CATEGORY_CREATE = "create"
        const val CATEGORY_DIAGRAM = "diagram"
        const val CATEGORY_BROWSER = "browser"
    }
}
