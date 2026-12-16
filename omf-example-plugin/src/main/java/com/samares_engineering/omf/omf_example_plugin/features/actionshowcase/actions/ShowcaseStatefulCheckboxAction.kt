package com.samares_engineering.omf.omf_example_plugin.features.actionshowcase.actions

import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Element
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.NamedElement
import com.samares_engineering.omf.omf_core_framework.errormanagement2.logging.OMFLogger2
import com.samares_engineering.omf.omf_core_framework.errormanagement2.logging.log.OMFLog
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.annotations.BrowserAction
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.annotations.DiagramAction
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.annotations.MDAction
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.annotations.MenuAction
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.stateactions.StateAction
import java.util.concurrent.ConcurrentHashMap

/**
 * Demonstrates: stateful checkbox action — appears with a checkmark in context menus and menus.
 *
 * Extend StateAction instead of ElementUIAction. The additional contract:
 *   - checkState(selectedElements): Boolean  → current visual check state (true = checked)
 *   - actionToPerform(selectedElements)      → called when the user clicks; toggle the state here
 *
 * Under the hood:
 *   StateAction replaces the three NMAction objects with MDStateAction subclasses
 *   (StateBrowserAction, StateDiagramAction, StateMenuAction). MDStateAction.updateState()
 *   calls getState() which is wired to checkState().
 *
 * Per-element state:
 *   The tick belongs to the selected elements: tick package A, select package B, and B's menu shows
 *   no tick; select A again and it does. checkState receives the current selection each time the
 *   menu is shown (OMF reads it live), never the one of the last run.
 *
 * Scope note:
 *   The ticked element ids are kept in memory for the MagicDraw session only. To keep such a state
 *   with the model, store it in a tagged value or a project option instead.
 */
@BrowserAction
@DiagramAction
@MenuAction
@MDAction(actionName = "Showcase: Stateful Checkbox", category = "OMFShowcase")
class ShowcaseStatefulCheckboxAction : StateAction() {

    private val tickedIds: MutableSet<String> = ConcurrentHashMap.newKeySet()

    override fun checkAvailability(selectedElements: List<Element>): Boolean =
        isProjectOpened && selectedElements.isNotEmpty()

    /** Ticked when every selected element is. */
    override fun checkState(selectedElement: List<Element>): Boolean =
        selectedElement.isNotEmpty() && selectedElement.all { it.id in tickedIds }

    override fun actionToPerform(selectedElements: List<Element>) {
        val tick = !checkState(selectedElements)
        selectedElements.forEach { if (tick) tickedIds.add(it.id) else tickedIds.remove(it.id) }
        val names = selectedElements.joinToString { (it as? NamedElement)?.name ?: it.humanName }
        OMFLogger2.toAll().log(
            OMFLog()
                .bold("Checkbox Action")
                .text(" $names → now ")
                .bold(if (tick) "CHECKED ✓" else "UNCHECKED")
        )
    }
}
