package com.samares_engineering.omf.omf_example_plugin.test.suites.testcases.frameworkfixes

import org.junit.After
import org.junit.Before
import org.junit.Test
import com.nomagic.magicdraw.core.Project
import com.nomagic.magicdraw.core.options.ProjectOptions
import com.nomagic.magicdraw.properties.BooleanProperty
import com.samares_engineering.omf.omf_core_framework.feature.registrables.options.option.AOptionListener
import com.samares_engineering.omf.omf_core_framework.feature.registrables.options.option.OptionImpl
import com.samares_engineering.omf.omf_core_framework.feature.registrables.options.option.OptionKind
import java.beans.PropertyChangeEvent
import java.util.concurrent.CopyOnWriteArrayList

/**
 * A listener on a *project* option used to be hung on `OMFUtils.getProject().getOptions()` at registration:
 * with no project open (MagicDraw start-up, where features register) that threw an NPE and the whole plugin
 * failed to load; with one open, only that project was listened to, and every project option change fired it.
 */
class T3_ProjectOptionListener : AFrameworkTestCase() {

    private val heard = CopyOnWriteArrayList<PropertyChangeEvent>()
    private val listened = OptionImpl(BooleanProperty(LISTENED_ID, false), GROUP, null, OptionKind.Project)
    private val other = OptionImpl(BooleanProperty(OTHER_ID, false), GROUP, null, OptionKind.Project)

    @Before
    public override fun setUpTest() {
        super.setUpTest()
        closeAllProjects()
        listened.addListenerToRegister(object : AOptionListener() {
            override fun propertyChange(evt: PropertyChangeEvent) {
                heard.add(evt)
            }
        })
    }

    @After
    public override fun tearDownTest() {
        listened.unregister()
        other.unregister()
        closeAllProjects()
        super.tearDownTest()
    }

    @Test
    fun testListenerHearsItsOptionInEveryProjectAndNothingElse() {
        // No project open, as at MagicDraw start-up.
        onEdt {
            listened.register()
            other.register()
        }

        val first = createProject()
        val second = createProject()

        setInOptionsDialog(first, LISTENED_ID, true)
        assertEquals("one change in the first project", 1, heard.size)
        assertChange(heard[0], first, false, true)

        setInOptionsDialog(second, LISTENED_ID, true)
        assertEquals("one change in the second project", 2, heard.size)
        assertChange(heard[1], second, false, true)

        setInOptionsDialog(first, OTHER_ID, true)
        assertEquals("another option's change is not heard", 2, heard.size)

        setInOptionsDialog(first, LISTENED_ID, true)
        assertEquals("applying the same value again is not a change", 2, heard.size)

        onEdt { listened.unregister() }
        setInOptionsDialog(first, LISTENED_ID, false)
        assertEquals("nothing is heard once the option is unregistered", 2, heard.size)
    }

    @Test
    fun testListenerHearsAProjectOpenedBeforeRegistration() {
        val project = createProject()
        onEdt { listened.register() }

        setInOptionsDialog(project, LISTENED_ID, true)
        assertEquals(1, heard.size)
        assertChange(heard[0], project, false, true)
    }

    private fun assertChange(event: PropertyChangeEvent, project: Project, old: Any, new: Any) {
        assertSame("the event's source is the project's options", project.options, event.source)
        assertEquals(LISTENED_ID, event.propertyName)
        assertEquals(old, event.oldValue)
        assertEquals(new, event.newValue)
    }

    /**
     * Changes a project option the way the Options > Project dialog's OK does: `ProjectOptions` receives the edited
     * copy of the category and applies it, which is what notifies its listeners. `Property.setValue` alone
     * notifies nobody.
     */
    private fun setInOptionsDialog(project: Project, id: String, value: Boolean) = onEdt {
        val options = project.options
        val edited = options.getManager(ProjectOptions.PROJECT_GENERAL_PROPERTIES)!!.clone()
        edited.getProperty(id)!!.value = value
        options.propertyChange(PropertyChangeEvent(this, ProjectOptions.PROJECT_GENERAL_PROPERTIES, null, edited))
    }

    companion object {
        private const val GROUP = "OMF tests"
        private const val LISTENED_ID = "OMF test: listened project option"
        private const val OTHER_ID = "OMF test: other project option"
    }
}
