/*******************************************************************************
 * @copyright Copyright (c) 2022-2026 Quentin Cespédès
 * @Licence: EPL 2.0
 * @since 0.0.0
 ******************************************************************************/
package com.samares_engineering.omf.omf_public_features.mergefeature

import com.nomagic.magicdraw.openapi.uml.ModelElementsManager
import com.nomagic.magicdraw.openapi.uml.ReadOnlyElementException
import com.nomagic.magicdraw.sysml.util.SysMLProfile
import com.nomagic.magicdraw.uml.Finder
import com.nomagic.uml2.ext.jmi.helpers.StereotypesHelper
import com.nomagic.magicdraw.uml2.Connectors
import com.nomagic.magicdraw.core.Project
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Association
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Class
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Element
import com.nomagic.uml2.ext.magicdraw.classes.mdinterfaces.Interface
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Package
import com.nomagic.uml2.ext.magicdraw.mdprofiles.Profile as MdProfile
import com.nomagic.uml2.ext.magicdraw.mdprofiles.Stereotype
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.NamedElement
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Property
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Type
import com.nomagic.uml2.ext.magicdraw.compositestructures.mdinternalstructures.Connector
import com.nomagic.uml2.ext.magicdraw.compositestructures.mdinternalstructures.ConnectorEnd
import com.nomagic.uml2.ext.magicdraw.compositestructures.mdports.Port
import com.samares_engineering.omf.omf_core_framework.errormanagement2.exceptions.OMFCriticalException
import com.samares_engineering.omf.omf_core_framework.utils.profile.Profile

internal object MergeSupport {

    /** SysML Block / ConstraintBlock (dérivés inclus) ou stéréotype profil listé dans [MergeBlocksConfig]. */
    fun isMergeableBlock(clazz: Class): Boolean {
        if (clazz is Interface || clazz is Association) return false
        val sysml = Profile._getSysml()
        if (sysml.interfaceBlock().`is`(clazz)) return false
        val blockStereotype = sysml.block().stereotype
        if (blockStereotype != null && StereotypesHelper.hasStereotypeOrDerived(clazz, blockStereotype)) {
            return true
        }
        if (sysml.constraintBlock().`is`(clazz)) return true
        return MergeBlocksConfig.additionalBlockStereotypeNames.any { name ->
            clazz.appliedStereotype.any { it.name.equals(name, ignoreCase = true) } ||
                findStereotypeByName(name)?.let { StereotypesHelper.hasStereotypeOrDerived(clazz, it) } == true
        }
    }

    @Suppress("DEPRECATION")
    private fun findStereotypeByName(name: String): Stereotype? {
        val project = com.samares_engineering.omf.omf_core_framework.utils.OMFUtils.getProject() ?: return null
        val profiles: Collection<MdProfile> = StereotypesHelper.getAllProfiles(project)
        fun stereotypesOf(pkg: Package): Sequence<Stereotype> =
            pkg.ownedStereotype.asSequence() +
                pkg.nestedPackage.asSequence().flatMap { stereotypesOf(it) }
        return profiles.asSequence()
            .flatMap { stereotypesOf(it) }
            .firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?: StereotypesHelper.getStereotype(project, name)
    }

    fun reparentWithUniqueName(element: Element, newOwner: Element, takenNames: MutableSet<String>) {
        (element as? NamedElement)?.name?.let { current ->
            val unique = uniqueName(current, takenNames)
            takenNames.add(unique)
            element.name = unique
        }
        element.owner = newOwner
    }

    fun retypeTypedBy(project: Project, from: Class, to: Class) {
        Finder.byTypeRecursively()
            .find<Property>(project, arrayOf(Property::class.java))
            .filter { it.type == from }
            .forEach { it.type = to }
    }

    fun portsTypedBy(project: Project, type: Type): List<Port> =
        Finder.byTypeRecursively()
            .find<Port>(project, arrayOf(Port::class.java))
            .filter { it.type == type }

    fun partsTypedBy(project: Project, block: Class): List<Property> =
        Finder.byTypeRecursively()
            .find<Property>(project, arrayOf(Property::class.java))
            .filter { it !is Port && it.type == block }

    fun interfaceBlockExclusiveTo(project: Project, interfaceBlock: Class, selectedPorts: Set<Port>): Boolean {
        val users = portsTypedBy(project, interfaceBlock).toSet()
        return users.isNotEmpty() && users.all { it in selectedPorts }
    }

    fun rewirePortConnectors(from: Port, to: Port) {
        val connectors = Connectors.collectConnectors(from).toList()
        connectors.forEach { connector -> rewireConnectorEnd(connector, from, to) }
    }

    fun rewirePartConnectors(from: Property, to: Property) {
        from._connectorEndOfPartWithPort.forEach { end ->
            end.partWithPort = to
        }
        Connectors.collectConnectors(from).forEach { connector ->
            rewireConnectorPath(connector, from, to)
        }
    }

    private fun rewireConnectorEnd(connector: Connector, from: Port, to: Port) {
        connector.end.forEach { end ->
            if (end.role == from) {
                end.role = to
            }
            if (end.partWithPort == from) {
                end.partWithPort = to
            }
            rewireConnectorPath(end, from, to)
        }
    }

    private fun rewireConnectorPath(connector: Connector, from: Element, to: Element) {
        connector.end.forEach { rewireConnectorPath(it, from, to) }
    }

    private fun rewireConnectorPath(end: ConnectorEnd, from: Element, to: Element) {
        val path = Profile._getSysml().elementPropertyPath().getPropertyPath(end)
        if (path.contains(from)) {
            val updated = path.map { if (it == from) to else it }
            Profile._getSysml().elementPropertyPath().setPropertyPath(end, updated)
        }
    }

    fun removeElement(element: Element) {
        try {
            ModelElementsManager.getInstance().removeElement(element)
        } catch (e: ReadOnlyElementException) {
            throw OMFCriticalException("Cannot remove element ${element.humanName}", e)
        }
    }

    fun flowPropertyDirection(flow: Property): SysMLProfile.FlowDirectionKindEnum? =
        Profile._getSysml().flowProperty().getDirection(flow)

    fun setFlowPropertyDirection(flow: Property, direction: SysMLProfile.FlowDirectionKindEnum) {
        Profile._getSysml().flowProperty().setDirection(flow, direction)
    }

    fun widenDirection(
        a: SysMLProfile.FlowDirectionKindEnum?,
        b: SysMLProfile.FlowDirectionKindEnum?,
    ): SysMLProfile.FlowDirectionKindEnum {
        if (a == null) return b ?: SysMLProfile.FlowDirectionKindEnum.INOUT
        if (b == null) return a
        if (a == b) return a
        return SysMLProfile.FlowDirectionKindEnum.INOUT
    }

    fun uniqueName(base: String, taken: Set<String>): String {
        if (base !in taken) return base
        var i = 2
        while ("$base$i" in taken) i++
        return "$base$i"
    }

    fun retypePorts(project: Project, from: Class, to: Class) {
        portsTypedBy(project, from).forEach { it.type = to }
    }

    fun retypeParts(project: Project, from: Class, to: Class) {
        partsTypedBy(project, from).forEach { it.type = to }
    }
}
