/*******************************************************************************
 * @copyright Copyright (c) 2026 Quentin Cespédès
 * @Licence: EPL 2.0
 * @since 0.0.0
 ******************************************************************************/
package com.samares_engineering.omf.omf_core_framework.feature.registrables.simulationsignal.state

import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Element
import com.nomagic.uml2.ext.magicdraw.statemachines.mdbehaviorstatemachines.State

/**
 * Holds current active states for a MagicDraw context element (typically a SysML Block)
 * during simulation. One entry per state-machine region (orthogonal regions supported).
 */
class BlockStateMonitor internal constructor(val contextBlock: Element) {

    private val currentStateByRegionId = linkedMapOf<String, State>()

    fun getCurrentStates(): List<State> = currentStateByRegionId.values.toList()

    fun setCurrentStates(states: List<State>?) {
        currentStateByRegionId.clear()
        states?.forEach { setCurrentState(it) }
    }

    fun setCurrentState(state: State?) {
        if (state == null) return
        val region = state.container
        val regionKey = region?.id ?: "_default"
        currentStateByRegionId[regionKey] = state
    }

    fun clear() {
        currentStateByRegionId.clear()
    }
}
