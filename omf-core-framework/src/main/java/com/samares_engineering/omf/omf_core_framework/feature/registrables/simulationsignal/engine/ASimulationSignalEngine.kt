/*******************************************************************************
 * @copyright Copyright (c) 2026 Quentin Cespédès
 * @Licence: EPL 2.0
 * @since 0.0.0
 ******************************************************************************/
package com.samares_engineering.omf.omf_core_framework.feature.registrables.simulationsignal.engine

import com.samares_engineering.omf.omf_core_framework.errormanagement2.OMFBarrierExecutor
import com.samares_engineering.omf.omf_core_framework.feature.OMFFeature
import com.samares_engineering.omf.omf_core_framework.feature.registrables.simulationsignal.SimulationSignalAction
import com.samares_engineering.omf.omf_core_framework.feature.registrables.simulationsignal.SimulationSignalEvent

open class ASimulationSignalEngine : SimulationSignalEngine {

    private val actions = mutableListOf<SimulationSignalAction>()
    private var featureRef: OMFFeature? = null
    private var activatedRef: Boolean = true

    override fun initRegistrableItem(feature: OMFFeature) {
        featureRef = feature
    }

    override fun activate() {
        activatedRef = true
    }

    override fun deactivate() {
        activatedRef = false
    }

    override fun isActivated(): Boolean = activatedRef

    override fun getAllMatchingActions(event: SimulationSignalEvent): List<SimulationSignalAction> {
        if (!activatedRef) return emptyList()
        val toExecute = mutableListOf<SimulationSignalAction>()
        for (action in actions) {
            if (isActionMatching(event, action)) {
                toExecute.add(action)
                // Console logging disabled: one line per CST signal hurts simulation throughput.
                // OMFLogger.statusToSystemConsole(
                //     "Triggered simulation signal action: ${action.javaClass.simpleName} for signal: ${event.signalName}"
                // )
                if (action.isBlocking()) break
            }
        }
        return toExecute
    }

    private fun isActionMatching(event: SimulationSignalEvent, action: SimulationSignalAction): Boolean {
        val matching = OMFBarrierExecutor.executeWithinBarrier(
            { action.isActivated() && action.matches(event) },
            featureRef
        ) as? Boolean
        return matching == true
    }

    override fun processAllMatchingActions(event: SimulationSignalEvent): Boolean {
        val matching = getAllMatchingActions(event)
        if (matching.isEmpty()) return false
        matching.forEach { action ->
            OMFBarrierExecutor.executeInSessionWithinBarrier(
                { action.process(event) },
                featureRef
            )
        }
        return true
    }

    override fun addSimulationSignalAction(action: SimulationSignalAction) {
        action.setSimulationSignalEngine(this)
        actions.add(action)
    }

    override fun addAllSimulationSignalActions(actions: List<SimulationSignalAction>) {
        actions.forEach { addSimulationSignalAction(it) }
    }

    override fun getSimulationSignalActions(): List<SimulationSignalAction> = actions

    override fun removeSimulationSignalAction(action: SimulationSignalAction) {
        actions.remove(action)
    }

    override fun removeAllSimulationSignalActions() {
        actions.clear()
    }

    override fun getFeature(): OMFFeature =
        featureRef ?: throw IllegalStateException("Feature not initialized on SimulationSignalEngine")
}
