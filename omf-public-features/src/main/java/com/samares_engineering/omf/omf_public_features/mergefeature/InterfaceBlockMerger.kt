/*******************************************************************************
 * @copyright Copyright (c) 2022-2026 Quentin Cespédès
 * @Licence: EPL 2.0
 * @since 0.0.0
 ******************************************************************************/
package com.samares_engineering.omf.omf_public_features.mergefeature

import com.nomagic.magicdraw.core.Project
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Class
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Element
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Property
import com.nomagic.uml2.ext.magicdraw.compositestructures.mdports.Port
import com.samares_engineering.omf.omf_core_framework.factory.SysMLFactory
import com.samares_engineering.omf.omf_core_framework.utils.profile.Profile

/**
 * Fusionne plusieurs InterfaceBlocks : contenu (FlowProperties, ports imbriqués) dans [target],
 * puis supprime les sources si [deleteSources].
 */
object InterfaceBlockMerger {

    fun mergeInto(
        project: Project,
        sources: List<Class>,
        target: Class,
        deleteSources: Boolean,
    ) {
        val distinct = sources.filter { it != target }.distinct()
        distinct.forEach { source -> mergeOneInto(project, source, target) }
        if (deleteSources) {
            distinct.forEach { MergeSupport.removeElement(it) }
        }
    }

    /**
     * Fusionne les InterfaceBlocks des ports sélectionnés.
     * Si chaque IB n'est référencé que par ces ports, fusion in-place dans le type du port survivant.
     * Sinon, crée un nouvel InterfaceBlock fusionné sous [interfaceOwner].
     */
    fun mergeForPorts(
        project: Project,
        selectedPorts: List<Port>,
        survivor: Port,
        interfaceOwner: Element,
    ): Class? {
        val interfaceBlocks = selectedPorts
            .mapNotNull { port -> port.type as? Class }
            .filter { Profile._getSysml().interfaceBlock().`is`(it) }
            .distinct()

        if (interfaceBlocks.isEmpty()) return null
        if (interfaceBlocks.size == 1) return interfaceBlocks.first()

        val selectedSet = selectedPorts.toSet()
        val canReuse = interfaceBlocks.all { MergeSupport.interfaceBlockExclusiveTo(project, it, selectedSet) }

        if (canReuse) {
            val target = (survivor.type as? Class)?.takeIf { Profile._getSysml().interfaceBlock().`is`(it) }
                ?: interfaceBlocks.first()
            mergeInto(project, interfaceBlocks, target, deleteSources = true)
            return target
        }

        val merged = SysMLFactory.getInstance().createInterfaceBlock(interfaceOwner)
        merged.name = survivor.name?.takeIf { it.isNotBlank() }?.let { "${it}_merged" }
            ?: "Merged Interface"
        mergeInto(project, interfaceBlocks, merged, deleteSources = false)
        return merged
    }

    /** Fusionne une sélection d'InterfaceBlocks (action dédiée) dans le premier élément. */
    fun mergeSelection(project: Project, selected: List<Class>): Class {
        val target = selected.first()
        mergeInto(project, selected, target, deleteSources = true)
        return target
    }

    private fun mergeOneInto(project: Project, source: Class, target: Class) {
        MergeSupport.retypePorts(project, source, target)

        val takenNames = target.ownedElement.filterIsInstance<Property>()
            .mapNotNull { it.name }
            .toMutableSet()

        source.ownedElement.toList().forEach { owned ->
            when {
                owned is Property && Profile._getSysml().flowProperty().`is`(owned) -> {
                    mergeFlowProperty(owned, target, takenNames)
                }
                owned is Port -> {
                    val name = MergeSupport.uniqueName(owned.name ?: "port", takenNames)
                    takenNames.add(name)
                    owned.owner = target
                    owned.name = name
                }
                owned is Property -> {
                    val name = MergeSupport.uniqueName(owned.name ?: "property", takenNames)
                    takenNames.add(name)
                    owned.owner = target
                    owned.name = name
                }
            }
        }
    }

    private fun mergeFlowProperty(source: Property, target: Class, takenNames: MutableSet<String>) {
        val existing = target.ownedElement.filterIsInstance<Property>()
            .filter { Profile._getSysml().flowProperty().`is`(it) }
            .firstOrNull { sameFlowIdentity(it, source) }

        if (existing == null) {
            val name = MergeSupport.uniqueName(source.name ?: "flow", takenNames)
            takenNames.add(name)
            source.owner = target
            source.name = name
            return
        }

        val mergedDir = MergeSupport.widenDirection(
            MergeSupport.flowPropertyDirection(existing),
            MergeSupport.flowPropertyDirection(source),
        )
        MergeSupport.setFlowPropertyDirection(existing, mergedDir)
        MergeSupport.removeElement(source)
    }

    private fun sameFlowIdentity(a: Property, b: Property): Boolean {
        if (a.name != null && a.name == b.name) return true
        val typeA = a.type
        val typeB = b.type
        return typeA != null && typeA == typeB
    }
}
