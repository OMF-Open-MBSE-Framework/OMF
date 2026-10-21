/*******************************************************************************
 * @copyright Copyright (c) 2026 Quentin Cespédès
 * @Licence: EPL 2.0
 * @since 0.0.0
 ******************************************************************************/
package com.samares_engineering.omf.omf_core_framework.feature.registrables.simulationsignal.trace

import com.nomagic.uml2.ext.magicdraw.actions.mdbasicactions.Action

/** One activation of a UML activity action during simulation, in visitation order. */
data class ActivityActionVisit(
    val action: Action,
    val index: Int,
    val executionId: String,
)

/** Ordered trace of activity actions activated during the current simulation execution. */
class ActivityActionTrace private constructor() {

    private val visitsList = mutableListOf<ActivityActionVisit>()

    fun record(action: Action, executionId: String): ActivityActionVisit {
        val visit = ActivityActionVisit(action, visitsList.size + 1, executionId)
        visitsList.add(visit)
        return visit
    }

    val visits: List<ActivityActionVisit>
        get() = visitsList.toList()

    fun clear() {
        visitsList.clear()
    }

    companion object {
        @JvmStatic
        fun getInstance(): ActivityActionTrace = InstanceHolder.INSTANCE

        private object InstanceHolder {
            val INSTANCE = ActivityActionTrace()
        }
    }
}
