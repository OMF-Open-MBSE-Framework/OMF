/*******************************************************************************
 * @copyright Copyright (c) 2022-2026 Quentin Cespédès
 * @Licence: EPL 2.0
 * @since 0.0.0
 ******************************************************************************/
package com.samares_engineering.omf.omf_public_features.mergefeature

import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Element
import com.nomagic.uml2.ext.magicdraw.compositestructures.mdports.Port
import com.samares_engineering.omf.omf_core_framework.utils.OMFUtils

data class PortMergeResult(
    val survivor: Port,
    val removedPorts: List<Port>,
    val mergedInterface: com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Class?,
)

object PortMerger {

    fun merge(selectedPorts: List<Port>): PortMergeResult {
        require(selectedPorts.size >= 2) { "At least two ports are required to merge." }
        val survivor = selectedPorts.first()
        val duplicates = selectedPorts.drop(1)
        val project = OMFUtils.getProject()
            ?: throw IllegalStateException("No open project")

        val interfaceOwner = resolveInterfaceOwner(survivor)
        val mergedInterface = InterfaceBlockMerger.mergeForPorts(
            project,
            selectedPorts,
            survivor,
            interfaceOwner,
        )
        if (mergedInterface != null) {
            survivor.type = mergedInterface
        }

        duplicates.forEach { port ->
            MergeSupport.rewirePortConnectors(port, survivor)
            MergeSupport.removeElement(port)
        }

        return PortMergeResult(survivor, duplicates, mergedInterface)
    }

    private fun resolveInterfaceOwner(survivor: Port): Element {
        val fromType = (survivor.type as? com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Class)?.owner
        return fromType ?: survivor.owner ?: throw IllegalStateException("Cannot resolve InterfaceBlock owner")
    }
}
