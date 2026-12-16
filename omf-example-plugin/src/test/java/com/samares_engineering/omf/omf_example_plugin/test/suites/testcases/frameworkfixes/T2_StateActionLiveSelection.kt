package com.samares_engineering.omf.omf_example_plugin.test.suites.testcases.frameworkfixes

import com.nomagic.magicdraw.core.Project
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Element
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.annotations.BrowserAction
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.annotations.MDAction
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.annotations.MenuAction
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.stateactions.StateAction
import com.samares_engineering.omf.omf_example_plugin.OMFExamplePlugin
import com.samares_engineering.omf.omf_example_plugin.features.actionshowcase.ActionShowcaseFeature
import com.samares_engineering.omf.omf_test_framework.utils.TestHelper
import org.junit.After
import org.junit.Before
import org.junit.Test

/**
 * `StateAction`: the checkbox state used to be computed on the selection taken when the action last ran
 * (`getBrowserSelectedElements()`, a snapshot `init()` takes), not on the current one, so a per-element checkbox
 * showed the state of another element.
 *
 * The MagicDraw that runs the tests shows no containment tree selection (`Tree.openNode` and
 * `SelectInContainmentTreeAction` leave it empty), so the test action takes its "current selection" from
 * [TickedWhenSelected.selection] through `getSelectedBrowserElements()`, the live-selection method the state must
 * use. The agent desktop QA checks the same thing with the real tree.
 */
class T2_StateActionLiveSelection : AFrameworkTestCase() {

    private lateinit var project: Project

    @Before
    public override fun setUpTest() {
        super.setUpTest()
        project = createProject()
    }

    @After
    public override fun tearDownTest() {
        closeProject(project)
        super.tearDownTest()
    }

    @Test
    fun testCheckboxFollowsTheSelectionItIsShownFor() {
        val checked = createPackage(project, "Checked package")
        val unchecked = createPackage(project, "Unchecked package")
        val action = onEdt { TickedWhenSelected(checked) }
        // Availability runs inside the feature's barrier: lend the action the showcase feature.
        action.initRegistrableItem(
            TestHelper.findTestedPluginInstance(OMFExamplePlugin::class.java).features
                .single { it is ActionShowcaseFeature }
        )

        // Runs once on the checked package: the snapshot init() takes now is what the old code kept using.
        action.selection = listOf(checked)
        onEdt { action.init() }

        action.selection = listOf(unchecked)
        assertFalse("browser checkbox once another package is selected", onEdt { action.stateBrowserAction.state })
        assertFalse("menu checkbox once another package is selected", onEdt { action.stateMenuAction.state })

        // updateState is what MagicDraw calls before showing the menu: it must ask about the current selection too.
        onEdt { action.stateBrowserAction.updateState() }
        assertEquals(listOf<Element>(unchecked), action.lastAskedAbout)

        action.selection = listOf(checked)
        assertTrue("browser checkbox for the checked package", onEdt { action.stateBrowserAction.state })
        onEdt { action.stateMenuAction.updateState() }
        assertEquals(listOf<Element>(checked), action.lastAskedAbout)
        assertTrue("menu checkbox for the checked package", onEdt { action.stateMenuAction.state })
    }

    /** Checked when exactly [ticked] is selected; remembers what it was last asked about. */
    @BrowserAction
    @MenuAction
    @MDAction(actionName = "Test: ticked when selected", category = "OMFTests")
    private class TickedWhenSelected(private val ticked: Element) : StateAction() {
        /** What the containment tree would show selected. */
        @Volatile
        var selection: List<Element> = emptyList()

        @Volatile
        var lastAskedAbout: List<Element>? = null

        override fun getSelectedBrowserElements(): List<Element> = selection

        override fun checkAvailability(selectedElements: List<Element>): Boolean = true

        override fun checkState(selectedElement: List<Element>): Boolean {
            lastAskedAbout = selectedElement.toList()
            return selectedElement == listOf(ticked)
        }

        override fun actionToPerform(selectedElements: List<Element>) = Unit
    }
}
