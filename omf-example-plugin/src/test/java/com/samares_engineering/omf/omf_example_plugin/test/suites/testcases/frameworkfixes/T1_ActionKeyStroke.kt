package com.samares_engineering.omf.omf_example_plugin.test.suites.testcases.frameworkfixes

import org.junit.Test
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.AUIAction
import com.samares_engineering.omf.omf_example_plugin.OMFExamplePlugin
import com.samares_engineering.omf.omf_example_plugin.features.actionshowcase.actions.ShowcaseKeyboardShortcutAction
import com.samares_engineering.omf.omf_test_framework.utils.TestHelper
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import javax.swing.KeyStroke

/**
 * `@MDAction.keyStroke`: the split form `["ctrl", "shift", "F11"]` used to be joined with "->" and give no
 * shortcut, silently.
 */
class T1_ActionKeyStroke : AFrameworkTestCase() {

    private val ctrlShiftF11: KeyStroke =
        KeyStroke.getKeyStroke(KeyEvent.VK_F11, InputEvent.CTRL_DOWN_MASK or InputEvent.SHIFT_DOWN_MASK)

    @Test
    fun testOneStringForm() {
        assertEquals(ctrlShiftF11, AUIAction.parseKeyStroke(arrayOf("ctrl shift F11")))
    }

    @Test
    fun testSplitFormGivesTheSameShortcut() {
        assertEquals(ctrlShiftF11, AUIAction.parseKeyStroke(arrayOf("ctrl", "shift", "F11")))
        assertEquals(ctrlShiftF11, AUIAction.parseKeyStroke(arrayOf("ctrl shift", "F11")))
    }

    @Test
    fun testNoDeclarationGivesNoShortcut() {
        assertNull(AUIAction.parseKeyStroke(arrayOf()))
        assertNull(AUIAction.parseKeyStroke(arrayOf("", " ")))
    }

    @Test
    fun testInvalidDeclarationGivesNoShortcut() {
        assertNull(AUIAction.parseKeyStroke(arrayOf("ctrl", "shft", "F11")))
    }

    /** The showcase action declares the split form: each of its MagicDraw actions must carry the shortcut. */
    @Test
    fun testRegisteredActionCarriesTheSplitFormShortcut() {
        val plugin = TestHelper.findTestedPluginInstance(OMFExamplePlugin::class.java)
        val action = plugin.features
            .flatMap { it.uiActions ?: emptyList() }
            .filterIsInstance<ShowcaseKeyboardShortcutAction>()
            .single()
        assertEquals(ctrlShiftF11, action.keyStroke)
        assertEquals(listOf(ctrlShiftF11), action.menuNMAction!!.shortcuts)
        assertEquals(listOf(ctrlShiftF11), action.browserNMAction!!.shortcuts)
    }
}
