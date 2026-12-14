/*******************************************************************************
 * @copyright Copyright (c) 2026 Quentin Cespédès
 * @Licence: EPL 2.0
 * @since 0.0.0
 ******************************************************************************/
package com.samares_engineering.omf.omf_core_framework.feature.registrables.simulationsignal

import com.samares_engineering.omf.omf_core_framework.feature.registrables.simulationsignal.engine.SimulationSignalEngine
import java.util.Collections

/** Central registry for simulation signal engines. Populated by feature item registerers. */
class SimulationSignalDispatcher private constructor() {

    private val engines = Collections.synchronizedList(mutableListOf<SimulationSignalEngine>())

    fun registerEngine(engine: SimulationSignalEngine?) {
        if (engine != null && engine !in engines) {
            engines.add(engine)
        }
    }

    fun unregisterEngine(engine: SimulationSignalEngine?) {
        engines.remove(engine)
    }

    fun dispatch(event: SimulationSignalEvent?) {
        if (event == null) return
        val snapshot: List<SimulationSignalEngine>
        synchronized(engines) {
            snapshot = ArrayList(engines)
        }
        for (engine in snapshot) {
            if (engine.isActivated()) {
                engine.processAllMatchingActions(event)
            }
        }
    }

    companion object {
        @JvmStatic
        fun getInstance(): SimulationSignalDispatcher = InstanceHolder.INSTANCE

        private object InstanceHolder {
            val INSTANCE = SimulationSignalDispatcher()
        }
    }
}
