/*******************************************************************************
 * @copyright Copyright (c) 2026 Quentin Cespédès
 * @Licence: EPL 2.0
 * @since 0.0.0
 ******************************************************************************/
package com.samares_engineering.omf.omf_core_framework.feature.registrables.simulationsignal

import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Element
import java.util.Optional

/** OMF-neutral description of a UML signal observed during Cameo simulation execution. */
class SimulationSignalEvent(
    signalName: String,
    sourceElement: Element?,
    targetElement: Element?,
    executionId: String?,
    contextDescription: String?,
) {
    @JvmField
    val signalName: String = signalName

    @JvmField
    val sourceElement: Element? = sourceElement

    private val targetElement: Element? = targetElement
    private val executionId: String? = executionId
    private val contextDescription: String? = contextDescription

    fun getTargetElement(): Optional<Element> = Optional.ofNullable(targetElement)

    fun getExecutionId(): Optional<String> =
        Optional.ofNullable(executionId).filter { it.isNotEmpty() }

    fun getContextDescription(): Optional<String> =
        Optional.ofNullable(contextDescription).filter { it.isNotEmpty() }
}
