/*******************************************************************************
 * @copyright Copyright (c) 2026 Quentin Cespédès
 * @Licence: EPL 2.0
 * @since 0.0.0
 ******************************************************************************/
package com.samares_engineering.omf.omf_core_framework.feature.registrables.simulationsignal.state

import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Element
import java.util.Optional

/** Registry of [BlockStateMonitor] instances keyed by context block id. */
class BlockStateMonitorRegistry private constructor() {

    private val monitorsByBlockId = linkedMapOf<String, BlockStateMonitor>()

    fun register(block: Element): BlockStateMonitor {
        requireNotNull(block) { "block must not be null" }
        return monitorsByBlockId.computeIfAbsent(block.id) { BlockStateMonitor(block) }
    }

    fun find(block: Element?): Optional<BlockStateMonitor> {
        if (block == null) return Optional.empty()
        return Optional.ofNullable(monitorsByBlockId[block.id])
    }

    fun unregister(block: Element?) {
        if (block != null) {
            monitorsByBlockId.remove(block.id)
        }
    }

    /** Clears current states on all registered monitors without removing registrations. */
    fun clearAll() {
        monitorsByBlockId.values.forEach { it.clear() }
    }

    fun getRegisteredMonitors(): Collection<BlockStateMonitor> =
        monitorsByBlockId.values.toList()

    companion object {
        @JvmStatic
        fun getInstance(): BlockStateMonitorRegistry = InstanceHolder.INSTANCE

        private object InstanceHolder {
            val INSTANCE = BlockStateMonitorRegistry()
        }
    }
}
