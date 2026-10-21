/*******************************************************************************
 * @copyright Copyright (c) 2026 Quentin Cespédès
 * @Licence: EPL 2.0
 * @since 0.0.0
 ******************************************************************************/
package com.samares_engineering.omf.omf_core_framework.feature.registrables.simulationsignal.engine

import com.samares_engineering.omf.omf_core_framework.feature.RegistrableFeatureItem
import com.samares_engineering.omf.omf_core_framework.feature.registrables.simulationsignal.SimulationSignalAction
import com.samares_engineering.omf.omf_core_framework.feature.registrables.simulationsignal.SimulationSignalEvent

interface SimulationSignalEngine : RegistrableFeatureItem {
    fun getAllMatchingActions(event: SimulationSignalEvent): List<SimulationSignalAction>
    fun processAllMatchingActions(event: SimulationSignalEvent): Boolean
    fun addSimulationSignalAction(action: SimulationSignalAction)
    fun addAllSimulationSignalActions(actions: List<SimulationSignalAction>)
    fun getSimulationSignalActions(): List<SimulationSignalAction>
    fun removeSimulationSignalAction(action: SimulationSignalAction)
    fun removeAllSimulationSignalActions()
}
